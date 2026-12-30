package fr.lisiere.apps

import fr.lisiere.config.Folder
import fr.lisiere.config.HomeShortcut
import fr.lisiere.config.LauncherConfig
import java.text.Collator
import java.text.Normalizer

/** Une appli telle qu'on l'affiche, sous le nom choisi par l'utilisateur. */
data class ShownApp(val entry: AppEntry, val name: String) {
    val id get() = entry.id
}

sealed interface HomeItem {
    val id: String

    data class App(val app: ShownApp) : HomeItem {
        override val id get() = app.id
    }

    data class Group(val folder: Folder) : HomeItem {
        override val id get() = folder.id
    }

    data class Shortcut(val shortcut: HomeShortcut, val app: ShownApp, val name: String) : HomeItem {
        override val id get() = shortcut.id
    }
}

/** Les applis installées, vues à travers les réglages : noms, applis masquées, favoris et dossiers. */
class Catalog(entries: List<AppEntry>, private val config: LauncherConfig) {
    private val all: List<ShownApp> = run {
        val collator = Collator.getInstance()
        entries.map { ShownApp(it, config.names[it.id] ?: it.label) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    val apps: List<ShownApp> = all.filter { it.id !in config.hidden }
    val hidden: List<ShownApp> = all.filter { it.id in config.hidden }

    private val everyId = all.associateBy { it.id }
    private val byId = apps.associateBy { it.id }
    private val byLetter = apps.groupBy { letterOf(it.name) }

    /** Les lettres qui ont au moins une appli ; « # », pour le reste, vient en dernier. */
    val letters: List<Char> = byLetter.keys.sortedWith(compareBy({ it == OTHER }, { it }))

    val home: List<HomeItem> = config.favorites.orEmpty().mapNotNull { id ->
        byId[id]?.let(HomeItem::App) ?: config.folder(id)?.let(HomeItem::Group) ?: shortcut(id)
    }

    /** Les actions dont un mot commence par [query], sans celles des applis masquées. */
    fun searchShortcuts(query: String, shortcuts: List<HomeShortcut>): List<HomeItem.Shortcut> {
        val wanted = simplify(query.trim())
        if (wanted.length < 2) return emptyList()
        return shortcuts.filter { shortcut -> simplify(shortcut.label).let { it.startsWith(wanted) || " $wanted" in it } }
            .mapNotNull { shortcut -> byId[shortcut.app]?.let { HomeItem.Shortcut(shortcut, it, shortcut.label) } }.take(4)
    }

    /** Un raccourci posé sur l'accueil ; `null` si son appli n'est plus là. */
    fun shortcut(id: String): HomeItem.Shortcut? = config.shortcut(id)?.let { shortcut ->
        everyId[shortcut.app]?.let { HomeItem.Shortcut(shortcut, it, config.names[id] ?: shortcut.label) }
    }

    /** Masquée ou non : une appli masquée peut encore s'ouvrir depuis l'horloge ou la météo. */
    fun app(id: String): ShownApp? = everyId[id]

    fun startingWith(letter: Char): List<ShownApp> = byLetter[letter].orEmpty()

    fun inFolder(folder: Folder): List<ShownApp> = folder.apps.mapNotNull(byId::get)

    /** Les noms qui commencent par [query] d'abord, puis ceux dont un mot commence ainsi, puis les autres. */
    fun search(query: String): List<ShownApp> {
        val wanted = simplify(query.trim())
        if (wanted.isEmpty()) return apps
        return apps.mapNotNull { app -> rank(app, wanted)?.let { it to app } }.sortedBy { it.first }.map { it.second }
    }

    private fun rank(app: ShownApp, wanted: String): Int? = listOf(app.name, app.entry.label).mapNotNull { name ->
        val simple = simplify(name)
        when {
            simple.startsWith(wanted) -> 0
            simple.split(' ', '-').any { it.startsWith(wanted) } -> 1
            wanted in simple -> 2
            else -> null
        }
    }.minOrNull()

    companion object {
        const val OTHER = '#'
        private val accents = Regex("\\p{Mn}+")

        fun simplify(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase()

        fun letterOf(name: String): Char = simplify(name.trim()).firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: OTHER
    }
}
