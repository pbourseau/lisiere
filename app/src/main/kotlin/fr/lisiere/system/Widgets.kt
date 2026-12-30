package fr.lisiere.system

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

private class Host(context: Context) : AppWidgetHost(context, 1) {
    public override fun clearViews() = super.clearViews()
}

/** Ce qu'il faut retenir d'un ajout en cours, même si l'écran est recréé entre-temps. */
class PendingWidget {
    var id: Int? = null
}

/**
 * Les widgets de l'accueil : les choisir, demander à Android le droit de les afficher, les configurer, puis les
 * dessiner. [shown] donne les identifiants gardés dans les réglages.
 */
class Widgets(
    private val activity: ComponentActivity,
    private val pending: PendingWidget,
    private val shown: () -> List<Int>,
    private val onAdded: (Int) -> Unit,
) : DefaultLifecycleObserver {
    private val host = Host(activity.applicationContext)
    private val manager = AppWidgetManager.getInstance(activity)

    // Gardées d'une page à l'autre : les recréer à chaque retour sur l'accueil se verrait.
    private val views = mutableMapOf<Int, AppWidgetHostView>()

    /** Le widget visible de la pile, pour y revenir. */
    var current = 0

    private val permission = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = pending.id ?: return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) configureThenAdd(id) else cancel(id)
    }

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        // Un ajout interrompu laisse un identifiant que plus rien n'utilise.
        val used = shown() + listOfNotNull(pending.id)
        host.appWidgetIds.filter { it !in used }.forEach(host::deleteAppWidgetId)
    }

    // Une appli de widget trop lourde peut faire échouer l'appel : l'accueil doit s'afficher quand même.
    override fun onStart(owner: LifecycleOwner) {
        runCatching { host.startListening() }
    }

    override fun onStop(owner: LifecycleOwner) {
        runCatching { host.stopListening() }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        views.clear()
        host.clearViews()
    }

    fun available(): List<AppWidgetProviderInfo> = activity.getSystemService(UserManager::class.java).userProfiles
        .flatMap { manager.getInstalledProvidersForProfile(it) }
        .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }

    fun add(provider: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pending.id = id
        if (manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, null)) return configureThenAdd(id)
        permission.launch(
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile),
        )
    }

    private fun configureThenAdd(id: Int) {
        val info = manager.getAppWidgetInfo(id) ?: return cancel(id)
        val optional = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
        if (info.configure == null || info.widgetFeatures and optional == optional || !configure(id)) added(id)
    }

    fun configurable(id: Int): Boolean = manager.getAppWidgetInfo(id)?.let { it.configure != null && it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0 } == true

    /** Ouvre l'écran de réglage du widget ; `false` s'il n'y en a finalement pas. */
    fun configure(id: Int): Boolean = runCatching {
        val options = if (Build.VERSION.SDK_INT < 34) {
            null
        } else {
            ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        }
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, CONFIGURE, options)
    }.isSuccess

    /** À appeler depuis `onActivityResult` : Android n'offre pas d'autre voie pour l'écran de réglage. */
    fun onResult(request: Int, result: Int) {
        val id = pending.id
        // Sans ajout en cours, c'est un widget déjà posé qu'on vient de régler.
        if (request != CONFIGURE || id == null) return
        if (result == Activity.RESULT_OK) added(id) else cancel(id)
    }

    private fun added(id: Int) {
        pending.id = null
        current = shown().size
        onAdded(id)
    }

    private fun cancel(id: Int) {
        pending.id = null
        host.deleteAppWidgetId(id)
    }

    fun remove(id: Int) {
        views.remove(id)
        host.deleteAppWidgetId(id)
    }

    fun nameOf(id: Int): String? = manager.getAppWidgetInfo(id)?.loadLabel(activity.packageManager)

    /** La vue du widget, ou `null` si son appli n'est plus là. */
    fun view(id: Int): AppWidgetHostView? {
        val info = manager.getAppWidgetInfo(id) ?: return null
        val view = views.getOrPut(id) { host.createView(activity, id, info) }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    /** Dit au widget la place dont il dispose, en dp, pour qu'il choisisse sa présentation. */
    fun resize(id: Int, width: Float, height: Float) {
        val view = views[id] ?: return
        if (Build.VERSION.SDK_INT >= 31) {
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(width, height)))
        } else {
            @Suppress("DEPRECATION")
            view.updateAppWidgetSize(null, width.toInt(), height.toInt(), width.toInt(), height.toInt())
        }
    }

    private companion object {
        const val CONFIGURE = 42
    }
}

val LocalWidgets = staticCompositionLocalOf<Widgets> { error("Fourni par MainActivity") }
