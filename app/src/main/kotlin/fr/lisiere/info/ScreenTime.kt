package fr.lisiere.info

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** Le temps passé en un jour dans une appli, et combien de fois on y est entré. */
data class AppUsage(val millis: Long, val opens: Int) {
    val minutes: Int get() = (millis / 60_000).toInt()
}

data class DayUsage(val day: LocalDate, val apps: Map<String, AppUsage>) {
    fun millis(app: String? = null): Long = if (app == null) apps.values.sumOf { it.millis } else apps[app]?.millis ?: 0
}

/** La moyenne des jours finis dont Android se souvient ; `null` s'il n'y en a aucun. */
fun averageOf(week: List<DayUsage>, app: String? = null): Long? = week.dropLast(1).filter { it.apps.isNotEmpty() }.ifEmpty { null }?.let { days -> days.sumOf { it.millis(app) } / days.size }

/** Ce que le système note : un écran d'appli qui passe devant ou s'en va, ou le téléphone qui s'éteint ou redémarre. */
data class UsageMark(val kind: Kind, val time: Long, val packageName: String = "", val screen: String = "") {
    enum class Kind { FRONT, GONE, OFF, BOOT }
}

/** Additionne les moments où chaque appli est devant, entre [from] et [now]. */
fun usageOf(marks: List<UsageMark>, from: Long, now: Long): Map<String, AppUsage> {
    val millis = mutableMapOf<String, Long>()
    val opens = mutableMapOf<String, Int>()
    val fronts = mutableMapOf<String, MutableSet<String>>()
    val since = mutableMapOf<String, Long>()
    var last = ""
    var previous = from

    fun close(app: String, time: Long) {
        val start = since.remove(app) ?: return
        fronts.remove(app)
        millis.merge(app, time - start, Long::plus)
    }

    marks.forEach { mark ->
        val app = mark.packageName
        when (mark.kind) {
            UsageMark.Kind.FRONT -> {
                if (app != last) opens.merge(app, 1, Int::plus)
                last = app
                since.putIfAbsent(app, mark.time)
                fronts.getOrPut(app, ::mutableSetOf) += mark.screen
            }

            UsageMark.Kind.GONE -> if (last.isEmpty() && app !in since) {
                // La toute première marque du jour : l'appli était déjà ouverte à minuit.
                last = app
                opens[app] = 1
                millis.merge(app, mark.time - from, Long::plus)
            } else {
                fronts[app]?.let {
                    it -= mark.screen
                    if (it.isEmpty()) close(app, mark.time)
                }
            }

            UsageMark.Kind.OFF -> since.keys.toList().forEach { close(it, mark.time) }

            // Un arrêt brutal n'est pas noté : on s'en tient au dernier signe de vie.
            UsageMark.Kind.BOOT -> since.keys.toList().forEach { close(it, previous) }
        }
        previous = mark.time
    }
    since.keys.toList().forEach { close(it, now) }
    return millis.mapValues { (app, time) -> AppUsage(time, opens[app] ?: 1) }
}

/** Le temps d'écran de chaque jour, d'après le journal d'Android. Lu sur le téléphone, jamais enregistré. */
class ScreenTimeSource(private val context: Context) {
    fun allowed(): Boolean {
        val mode = context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Être sur un écran d'accueil, Lisière ou un autre, n'est pas passer du temps dans une appli. */
    private fun launchers(): Set<String> = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName }.toSet() - SETTINGS + context.packageName

    /** Par nom de paquet, sans les launchers ; vide sans l'autorisation. */
    suspend fun today(): Map<String, AppUsage> = on(LocalDate.now())

    /** Les sept derniers jours, aujourd'hui en dernier. Android oublie son journal au bout de quelques jours. */
    suspend fun week(): List<DayUsage> = (6L downTo 0).map { back -> LocalDate.now().minusDays(back).let { DayUsage(it, on(it)) } }

    private suspend fun on(day: LocalDate): Map<String, AppUsage> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyMap()
        fun startOf(day: LocalDate) = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val from = startOf(day)
        val now = minOf(System.currentTimeMillis(), startOf(day.plusDays(1)))
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, now) ?: return@withContext emptyMap()
        val event = UsageEvents.Event()
        val marks = buildList {
            while (events.getNextEvent(event)) {
                val kind = when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> UsageMark.Kind.FRONT
                    UsageEvents.Event.ACTIVITY_PAUSED -> UsageMark.Kind.GONE
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> UsageMark.Kind.OFF
                    UsageEvents.Event.DEVICE_STARTUP -> UsageMark.Kind.BOOT
                    else -> continue
                }
                add(UsageMark(kind, event.timeStamp, event.packageName.orEmpty(), event.className.orEmpty()))
            }
        }
        usageOf(marks, from, now) - launchers()
    }

    private companion object {
        // Les réglages d'Android se déclarent aussi comme accueil, pour le tout premier démarrage.
        const val SETTINGS = "com.android.settings"
    }
}
