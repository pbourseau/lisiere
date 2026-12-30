package fr.lisiere.info

import androidx.compose.runtime.compositionLocalOf
import fr.lisiere.apps.AppEntry

/** Une notification, réduite à ce que l'accueil en montre. */
data class Message(val key: String, val packageName: String, val work: Boolean, val title: String, val text: String, val time: Long, val canReply: Boolean) {
    /** « Léa : on se retrouve à 19 h ? » */
    val line: String get() = listOf(title, text).filter { it.isNotBlank() }.joinToString(" : ")
}

/** Les notifications rangées par appli, la plus récente d'abord. */
class Messages(all: List<Message>) {
    private val byApp = all.sortedByDescending { it.time }.groupBy { it.packageName to it.work }

    fun of(app: AppEntry): List<Message> = byApp[app.packageName to app.work].orEmpty()
}

val LocalMessages = compositionLocalOf { Messages(emptyList()) }
