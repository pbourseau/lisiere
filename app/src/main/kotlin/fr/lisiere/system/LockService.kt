package fr.lisiere.system

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.LocaleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import fr.lisiere.MainActivity
import fr.lisiere.R
import fr.lisiere.config.ConfigStore
import fr.lisiere.config.SessionEnd
import fr.lisiere.info.ScreenTimeSource
import fr.lisiere.info.SessionClock
import fr.lisiere.info.dayLimitOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** L'appli dont le temps vient de s'écouler : celui de cette ouverture ou, si [daily], celui du jour. */
data class Ended(val app: String, val minutes: Int, val close: Boolean, val daily: Boolean)

/**
 * Éteint l'écran, ce qu'Android ne permet qu'à un service d'accessibilité, et peut déplier les notifications.
 * Si une appli a une limite de temps, il écoute aussi laquelle est à l'écran. Il ne lit jamais ce qui est affiché.
 */
class LockService : AccessibilityService() {
    private val store by lazy { ConfigStore.of(this) }
    private val clock = SessionClock()
    private val timer = Handler(Looper.getMainLooper())
    private val usage by lazy { ScreenTimeSource(this) }
    private var scope: CoroutineScope? = null
    private var reading: Job? = null

    /** Quand le temps du jour sera écoulé si l'appli reste à l'écran ; `null` si on ne le sait pas ou si rien ne la limite. */
    private var dayEnd: Long? = null

    /** Les échéances déjà annoncées depuis que l'appli est à l'écran. */
    private val warned = mutableSetOf<Int>()

    /** L'appli qui était devant quand l'écran s'est éteint. */
    private var asleep: String? = null

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                asleep = clock.front ?: asleep
                show(null)
            } else if (!getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
                asleep?.let(::show)
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        _active.value = true
        registerReceiver(
            screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
        )
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).apply {
            launch { store.config.map { it.hasLimits }.distinctUntilChanged().collect(::listen) }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        _active.value = false
        scope?.let {
            it.cancel()
            unregisterReceiver(screen)
        }
        scope = null
        timer.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    /** Sans limite de temps, le service n'est prévenu de rien. */
    private fun listen(on: Boolean) {
        serviceInfo = serviceInfo?.apply { eventTypes = if (on) AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0 } ?: return
        if (on) schedule() else show(null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString() ?: return
        // Seul l'accueil compte pour Lisière, pas le mot qu'elle affiche par-dessus une appli.
        if (app == packageName && event.className != MainActivity::class.java.name) return
        if (app != clock.front && isApp(app)) show(app)
    }

    /** Le clavier, le volet des notifications ou une demande d'autorisation passent devant une appli sans qu'on la quitte. */
    private fun isApp(name: String): Boolean {
        if (getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == name }) return false
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.getLaunchIntentForPackage(name) != null ||
            packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == name
    }

    private fun show(app: String?) {
        if (app != null) asleep = null
        clock.show(app, SystemClock.elapsedRealtime())
        dayEnd = null
        warned.clear()
        schedule()
        checkDay()
    }

    /** Attend la prochaine échéance de l'appli à l'écran : fin de l'ouverture, fin du temps du jour, ou une minute avant. */
    private fun schedule() {
        timer.removeCallbacksAndMessages(null)
        val app = clock.front ?: return
        val now = SystemClock.elapsedRealtime()
        val session = store.config.value.sessionOf(app)
        val sessionLeft = session?.let { (_, limit) -> limit.minutes * 60_000L - clock.spent(app, now) }
        if (session != null && sessionLeft != null && sessionLeft <= 0) {
            return end(app, Ended(session.first, session.second.minutes, close = session.second.end == SessionEnd.CLOSE, daily = false))
        }
        val dayLeft = dayEnd?.let { it - now }
        // Le temps du jour se relit avant de conclure : minuit a pu passer.
        if (dayLeft != null && dayLeft <= 0) {
            dayEnd = null
            return checkDay()
        }
        listOf(sessionLeft?.takeIf { session.second.minutes > 1 }, dayLeft).forEachIndexed { which, left ->
            if (left != null && left <= WARNING && warned.add(which)) warn(left)
        }
        listOfNotNull(sessionLeft, dayLeft).flatMap { listOf(it, it - WARNING) }.filter { it > 0 }.minOrNull()?.let { timer.postDelayed(::schedule, it) }
    }

    /** Lit le temps déjà passé aujourd'hui, si l'appli à l'écran a une limite par jour. */
    private fun checkDay() {
        reading?.cancel()
        val app = clock.front ?: return
        if (clock.isGranted(app) || dayLimitOf(app, store.config.value, emptyMap()) == null) return
        reading = scope?.launch {
            val limit = dayLimitOf(app, store.config.value, usage.today()) ?: return@launch
            if (limit.left <= 0) return@launch end(app, Ended(limit.app, limit.minutes, close = false, daily = true))
            dayEnd = SystemClock.elapsedRealtime() + limit.left
            schedule()
        }
    }

    private fun end(app: String, how: Ended) {
        ended = how
        show(null)
        // Fermée, l'appli peut être rouverte pour un nouveau tour ; sinon, y revenir sans confirmer redemande aussitôt.
        val home = if (how.close) {
            restart(app)
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        } else {
            Intent(this, MainActivity::class.java)
        }
        // L'appli ne doit pas croire que l'utilisateur la quitte, et continuer en petite fenêtre.
        startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))
    }

    /** Un mot en haut de l'écran, par-dessus l'appli, qui s'efface seul et laisse passer les touchers. */
    private fun warn(left: Long) {
        val density = resources.displayMetrics.density
        val text = inChosenLanguage().getString(if (left > WARNING - 5_000) R.string.warning_minute else R.string.warning_less)
        val view = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(0xF216323F.toInt())
                cornerRadius = 24 * density
            }
            setPadding((20 * density).toInt(), (12 * density).toInt(), (20 * density).toInt(), (12 * density).toInt())
        }
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (24 * density).toInt()
            windowAnimations = android.R.style.Animation_Toast
        }
        val windows = getSystemService(WindowManager::class.java)
        if (runCatching { windows.addView(view, place) }.isSuccess) view.postDelayed({ runCatching { windows.removeView(view) } }, WARNING_SHOWN)
    }

    /** Un service garde la langue du téléphone, même si l'utilisateur en a choisi une autre pour Lisière. */
    private fun inChosenLanguage(): Context {
        val chosen = if (Build.VERSION.SDK_INT >= 33) getSystemService(LocaleManager::class.java).applicationLocales else LocaleList.getEmptyLocaleList()
        return if (chosen.isEmpty) this else createConfigurationContext(Configuration(resources.configuration).apply { setLocales(chosen) })
    }

    override fun onInterrupt() = Unit

    companion object {
        private var instance: LockService? = null
        private const val WARNING = 60_000L
        private const val WARNING_SHOWN = 4_000L

        private var ended: Ended? = null
        private val _active = MutableStateFlow(false)
        val active: StateFlow<Boolean> = _active.asStateFlow()

        fun openNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true

        fun lock() {
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        /** L'appli dont le temps vient de s'écouler ; ne la donne qu'une fois. */
        fun takeEnded(): Ended? = ended.also { ended = null }

        /** Le temps de cette ouverture est écoulé, et l'utilisateur n'a pas confirmé. */
        fun isOver(app: String): Boolean = with(instance ?: return false) {
            val (_, limit) = store.config.value.sessionOf(app) ?: return false
            clock.spent(app, SystemClock.elapsedRealtime()) >= limit.minutes * 60_000L
        }

        fun grant(app: String) {
            instance?.clock?.grant(app, SystemClock.elapsedRealtime())
        }

        fun restart(app: String) {
            instance?.clock?.restart(app, SystemClock.elapsedRealtime())
        }
    }
}
