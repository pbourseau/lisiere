package fr.lisiere.config

import kotlinx.serialization.Serializable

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

/** Où prendre la météo. */
enum class WeatherPlace { NONE, CITY, POSITION }

/** Une ville trouvée par la recherche ; [region] la distingue de ses homonymes. */
@Serializable
data class City(val name: String, val region: String, val latitude: Double, val longitude: Double)

@Serializable
data class Folder(val id: String, val name: String, val apps: List<String> = emptyList())

/** Tout ce que l'utilisateur a choisi. Les applis y sont désignées par leur identifiant. */
@Serializable
data class LauncherConfig(
    /** Applis et dossiers de l'accueil, dans l'ordre ; `null` avant le premier lancement. */
    val favorites: List<String>? = null,
    val folders: List<Folder> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    /** Les applis qui demandent confirmation avant de s'ouvrir. */
    val paused: Set<String> = emptySet(),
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
    /** Les calendriers à montrer ; `null` pour ceux qu'Android déclare visibles. Propres à ce téléphone. */
    val calendars: Set<Long>? = null,
    /** Balayer vers le bas déplie les notifications ; de côté, ouvre l'appli choisie. */
    val swipeDown: Boolean = true,
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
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
    /** Les widgets de la pile. Leurs identifiants n'ont de sens que sur ce téléphone. */
    val widgets: List<Int> = emptyList(),
    val widgetHeight: WidgetHeight = WidgetHeight.MEDIUM,
) {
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

    /** Une appli n'est que dans un dossier à la fois, et quitte les favoris en y entrant. */
    fun putInFolder(folderId: String, app: String): LauncherConfig = takeOut(app)
        .updateFolder(folderId) { it.copy(apps = it.apps + app) }
        .copy(favorites = favorites.orEmpty() - app)

    fun takeOut(app: String): LauncherConfig = copy(folders = folders.map { it.copy(apps = it.apps - app) })

    /** Les applis du dossier ne sont pas perdues : elles restent dans l'alphabet. */
    fun deleteFolder(id: String): LauncherConfig = copy(folders = folders.filter { it.id != id }, favorites = favorites.orEmpty() - id)

    private fun updateFolder(id: String, change: (Folder) -> Folder) = copy(folders = folders.map { if (it.id == id) change(it) else it })
}
