package fr.lisiere.info

import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.packageOf

/** Une limite par jour et ce qui en est déjà passé ; [folder] est le nom du dossier si elle porte sur tout un dossier. */
data class DayLimit(val app: String, val minutes: Int, val used: Long, val folder: String? = null) {
    val left: Long get() = minutes * 60_000L - used
}

/** La limite par jour la plus proche pour ce paquet, la sienne ou celle de son dossier ; `null` s'il n'en a pas. */
fun dayLimitOf(packageName: String, config: LauncherConfig, usage: Map<String, AppUsage>): DayLimit? {
    fun used(packages: Set<String>) = packages.sumOf { usage[it]?.millis ?: 0 }
    val own = config.limits.filterKeys { packageOf(it) == packageName }.map { (app, minutes) -> DayLimit(app, minutes, used(setOf(packageName))) }
    val folders = config.folders.mapNotNull { folder ->
        val app = folder.apps.firstOrNull { packageOf(it) == packageName }
        if (app == null || folder.limit == null) null else DayLimit(app, folder.limit, used(folder.apps.map(::packageOf).toSet()), folder.name)
    }
    return (own + folders).minByOrNull { it.left }
}
