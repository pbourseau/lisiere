package fr.lisiere.config

import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.ZoneId

enum class IconStyle { COLOR, MONO, NONE }

enum class LauncherFont { FIGTREE, FRAUNCES, SPACE_MONO, SYSTEM }

enum class TextSize(val scale: Float) { SMALL(0.88f), NORMAL(1f), LARGE(1.18f) }

/** Le fond de l'accueil : celui du téléphone, ou un paysage dessiné par Lisière. */
enum class Background { PHONE, DUSK, LAGOON, NIGHT }

enum class WidgetHeight(val dp: Int) { SMALL(110), MEDIUM(180), LARGE(280) }

/** Les applis qu'on ouvre depuis l'horloge, la date, la météo et le bouton « Départ ». */
enum class QuickApp { CLOCK, CALENDAR, WEATHER, NAVIGATION }

/** Le sens d'un balayage de côté. */
enum class Side { LEFT, RIGHT }

/** Ce que fait un double tap sur le fond de l'accueil. */
enum class DoubleTap { LOCK, SEARCH, FOCUS, APP, NOTHING }

/** Les panneaux et les réglages : clairs, sombres, ou comme le téléphone. */
enum class PanelLook { LIGHT, DARK, SYSTEM }

@Serializable
data class Note(val text: String, val done: Boolean = false)

/** Le profil d'une séance de concentration : ses favoris sont les applis gardées. */
const val FOCUS = "focus"

/** Une plage de la journée, en minutes depuis minuit ; elle passe minuit si [to] ne vient pas après [from]. [days] va de 1, lundi, à 7. */
@Serializable
data class Slot(val from: Int, val to: Int, val days: Set<Int> = (1..7).toSet()) {
    operator fun contains(time: LocalDateTime): Boolean {
        val minute = time.hour * 60 + time.minute
        val today = time.dayOfWeek.value
        if (from < to) return today in days && minute in from until to
        // Après minuit, c'est encore la plage commencée la veille.
        return (today in days && minute >= from) || (time.minusDays(1).dayOfWeek.value in days && minute < to)
    }
}

/** D'autres favoris, pour une plage de la journée. */
@Serializable
data class Profile(val id: String, val name: String, val slot: Slot, val favorites: List<String> = emptyList())

/** Un raccourci d'appli posé parmi les favoris. */
@Serializable
data class HomeShortcut(val id: String, val app: String, val shortcut: String, val label: String)

/** Où prendre la météo. */
enum class WeatherPlace { NONE, CITY, POSITION }

/** Ce qui arrive au bout du temps par ouverture : redemander confirmation, ou revenir à l'accueil. */
enum class SessionEnd { ASK, CLOSE }

@Serializable
data class SessionLimit(val minutes: Int, val end: SessionEnd = SessionEnd.ASK)

/** Une ville trouvée par la recherche ; [region] la distingue de ses homonymes. */
@Serializable
data class City(val name: String, val region: String, val latitude: Double, val longitude: Double)

@Serializable
data class Folder(
    val id: String,
    val name: String,
    val apps: List<String> = emptyList(),
    /** Minutes par jour, toutes applis du dossier confondues. */
    val limit: Int? = null,
)

/** Le paquet d'une appli, par lequel son identifiant commence. */
fun packageOf(app: String): String = app.substringBefore('/')

/** Tout ce que l'utilisateur a choisi. Les applis y sont désignées par leur identifiant. */
@Serializable
data class LauncherConfig(
    /** Applis et dossiers de l'accueil, dans l'ordre ; `null` avant le premier lancement. */
    val favorites: List<String>? = null,
    val folders: List<Folder> = emptyList(),
    /** Les raccourcis que les favoris peuvent contenir. */
    val shortcuts: List<HomeShortcut> = emptyList(),
    /** Les favoris qui remplacent [favorites] à certaines heures. */
    val profiles: List<Profile> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    /** Les applis qui demandent confirmation avant de s'ouvrir. */
    val paused: Set<String> = emptySet(),
    /** Quand demander cette confirmation ; toujours si la liste est vide. */
    val pauseSlots: List<Slot> = emptyList(),
    /** Fin de la séance de concentration, en millisecondes ; passée ou nulle s'il n'y en a pas. Propre à ce téléphone. */
    val focusUntil: Long = 0,
    val focusMinutes: Int = 25,
    val focusApps: List<String> = emptyList(),
    /** Demander l'empreinte ou le code du téléphone avant de montrer les applis masquées. */
    val lockHidden: Boolean = false,
    val panels: PanelLook = PanelLook.SYSTEM,
    val wallpaperColors: Boolean = false,
    val showNotes: Boolean = false,
    val notes: List<Note> = emptyList(),
    /** Le dossier des sauvegardes automatiques et la date de la dernière. Propres à ce téléphone. */
    val backupFolder: String? = null,
    val backupAt: Long = 0,
    val icons: IconStyle = IconStyle.COLOR,
    val font: LauncherFont = LauncherFont.FIGTREE,
    val textSize: TextSize = TextSize.NORMAL,
    val background: Background = Background.PHONE,
    val railOnLeft: Boolean = false,
    val statusBarHidden: Boolean = false,
    val weather: WeatherPlace = WeatherPlace.NONE,
    val city: City? = null,
    /** Le minimum, le maximum et la pluie qui vient, sous la date. */
    val forecast: Boolean = true,
    val agenda: Boolean = false,
    /** Le prochain réveil, s'il sonne dans la journée. */
    val alarm: Boolean = true,
    /** Les calendriers à montrer ; `null` pour ceux qu'Android déclare visibles. Propres à ce téléphone. */
    val calendars: Set<Long>? = null,
    /** Balayer vers le bas déplie les notifications ; de côté, ouvre l'appli choisie. */
    val swipeDown: Boolean = true,
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
    val doubleTap: DoubleTap = DoubleTap.LOCK,
    val doubleTapApp: String? = null,
    /** La recherche ouvre l'appli dès qu'il n'en reste qu'une. */
    val openOnlyMatch: Boolean = true,
    val searchContacts: Boolean = false,
    /** Les applis choisies par l'utilisateur ; sinon, celles par défaut du téléphone. */
    val quickApps: Map<QuickApp, String> = emptyMap(),
    /** Les adresses proposées par le bouton « Départ » ; vides si l'utilisateur n'en veut pas. */
    val homeAddress: String = "",
    val workAddress: String = "",
    /** Ces deux-là attendent aussi l'accès aux notifications, donné dans les réglages d'Android. */
    val messages: Boolean = true,
    val music: Boolean = true,
    /** Le paquet du pack d'icônes, ou `null` pour les icônes d'origine. */
    val iconPack: String? = null,
    val screenTime: Boolean = false,
    /** Minutes par jour au-delà desquelles une appli demande confirmation. */
    val limits: Map<String, Int> = emptyMap(),
    /** Le temps accordé à chaque ouverture d'une appli. */
    val sessions: Map<String, SessionLimit> = emptyMap(),
    /** Secondes à attendre avant de pouvoir confirmer. */
    val pauseSeconds: Int = 5,
    /** Les widgets de la pile. Leurs identifiants n'ont de sens que sur ce téléphone. */
    val widgets: List<Int> = emptyList(),
    val widgetHeight: WidgetHeight = WidgetHeight.MEDIUM,
) {
    /** Une limite au moins : il faut savoir quelle appli est à l'écran. */
    val hasLimits: Boolean get() = sessions.isNotEmpty() || limits.isNotEmpty() || folders.any { it.limit != null }

    fun asksToOpen(app: String, now: LocalDateTime): Boolean =
        (app in paused && (pauseSlots.isEmpty() || pauseSlots.any { now in it })) || (focusAt(now) && app !in focusApps)

    fun focusAt(now: LocalDateTime): Boolean = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() < focusUntil

    fun profileAt(now: LocalDateTime): String? = if (focusAt(now)) FOCUS else profiles.firstOrNull { now in it.slot }?.id

    /** Les réglages vus pendant ce profil : ses favoris prennent la place des autres. */
    fun during(profile: String?): LauncherConfig =
        if (profile == FOCUS) copy(favorites = focusApps) else profiles.firstOrNull { it.id == profile }?.let { copy(favorites = it.favorites) } ?: this

    /** Applique [change] aux réglages vus pendant ce profil ; les favoris changés sont les siens. */
    fun changeDuring(profile: String?, change: (LauncherConfig) -> LauncherConfig): LauncherConfig {
        if (profile == FOCUS) {
            val changed = change(during(FOCUS))
            // Les applis gardées se changent aussi depuis leur liste.
            return changed.copy(favorites = favorites, focusApps = if (changed.focusApps != focusApps) changed.focusApps else changed.favorites.orEmpty())
        }
        if (profiles.none { it.id == profile }) return change(this)
        val changed = change(during(profile))
        return changed.copy(favorites = favorites, profiles = changed.profiles.map { if (it.id == profile) it.copy(favorites = changed.favorites.orEmpty()) else it })
    }

    fun shortcut(id: String): HomeShortcut? = shortcuts.firstOrNull { it.id == id }

    fun toggleShortcut(shortcut: HomeShortcut): LauncherConfig = copy(shortcuts = shortcuts.filter { it.id != shortcut.id } + shortcut).toggleFavorite(shortcut.id)

    fun limitFolder(id: String, minutes: Int?): LauncherConfig = updateFolder(id) { it.copy(limit = minutes) }

    fun swipe(side: Side): String? = if (side == Side.LEFT) swipeLeft else swipeRight

    fun withSwipe(side: Side, app: String?): LauncherConfig = if (side == Side.LEFT) copy(swipeLeft = app) else copy(swipeRight = app)

    fun folder(id: String): Folder? = folders.firstOrNull { it.id == id }

    fun folderOf(app: String): Folder? = folders.firstOrNull { app in it.apps }

    fun toggleFavorite(id: String): LauncherConfig {
        val current = favorites.orEmpty()
        return copy(favorites = if (id in current) current - id else current + id)
    }

    /**
     * Échange [id] avec son voisin [step] places plus loin parmi [shown], les favoris affichés : une appli
     * masquée ou absente garde sa place sans bloquer les autres.
     */
    fun move(id: String, step: Int, shown: List<String>): LauncherConfig {
        val neighbour = shown.getOrNull(shown.indexOf(id) + step)
        if (id !in shown || neighbour == null) return this
        return copy(
            favorites = favorites.orEmpty().map {
                when (it) {
                    id -> neighbour
                    neighbour -> id
                    else -> it
                }
            },
        )
    }

    /** Donne aux favoris affichés l'ordre de [shown] ; les autres gardent leur place. */
    fun arrange(shown: List<String>): LauncherConfig {
        val next = shown.iterator()
        return copy(favorites = favorites.orEmpty().map { if (it in shown) next.next() else it })
    }

    /** Un nom vide rend à l'appli son nom d'origine. */
    fun renameApp(id: String, name: String): LauncherConfig = copy(names = if (name.isBlank()) names - id else names + (id to name.trim()))

    fun renameFolder(id: String, name: String): LauncherConfig = if (name.isBlank()) this else updateFolder(id) { it.copy(name = name.trim()) }

    fun hide(id: String): LauncherConfig = copy(hidden = hidden + id)

    fun show(id: String): LauncherConfig = copy(hidden = hidden - id)

    fun togglePause(id: String): LauncherConfig = copy(paused = if (id in paused) paused - id else paused + id)

    fun limit(id: String, minutes: Int?): LauncherConfig = copy(limits = if (minutes == null) limits - id else limits + (id to minutes))

    fun session(id: String, limit: SessionLimit?): LauncherConfig = copy(sessions = if (limit == null) sessions - id else sessions + (id to limit))

    /** L'appli limitée à chaque ouverture qui vient de ce paquet. */
    fun sessionOf(packageName: String): Pair<String, SessionLimit>? = sessions.entries.firstOrNull { packageOf(it.key) == packageName }?.toPair()

    fun moveWidget(id: Int, step: Int): LauncherConfig {
        val from = widgets.indexOf(id)
        if (from < 0 || from + step !in widgets.indices) return this
        return copy(widgets = widgets.toMutableList().apply { add(from + step, removeAt(from)) })
    }

    /** Le nouveau dossier prend la place de l'appli sur l'accueil, ou se met à la fin. */
    fun createFolder(folderId: String, name: String, app: String): LauncherConfig {
        val current = favorites.orEmpty()
        val placed = if (app in current) current.map { if (it == app) folderId else it } else current + folderId
        return takeOut(app).copy(favorites = placed).let { it.copy(folders = it.folders + Folder(folderId, name.trim(), listOf(app))) }
    }

    /** Un dossier ne se trouve que sur l'accueil : il doit figurer aussi parmi les favoris des autres moments. */
    fun showFolderEverywhere(id: String): LauncherConfig {
        fun with(current: List<String>) = if (id in current) current else current + id
        return copy(favorites = with(favorites.orEmpty()), profiles = profiles.map { it.copy(favorites = with(it.favorites)) })
    }

    /** Une appli n'est que dans un dossier à la fois, et quitte les favoris en y entrant. */
    fun putInFolder(folderId: String, app: String): LauncherConfig = takeOut(app)
        .updateFolder(folderId) { it.copy(apps = it.apps + app) }
        .copy(favorites = favorites.orEmpty() - app)

    fun takeOut(app: String): LauncherConfig = copy(folders = folders.map { it.copy(apps = it.apps - app) })

    /** Les applis du dossier ne sont pas perdues : elles restent dans l'alphabet. */
    fun deleteFolder(id: String): LauncherConfig = copy(
        folders = folders.filter { it.id != id },
        favorites = favorites.orEmpty() - id,
        profiles = profiles.map { it.copy(favorites = it.favorites - id) },
    )

    private fun updateFolder(id: String, change: (Folder) -> Folder) = copy(folders = folders.map { if (it.id == id) change(it) else it })
}
