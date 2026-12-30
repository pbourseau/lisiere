package fr.lisiere

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.lisiere.apps.AppRepository
import fr.lisiere.apps.Catalog
import fr.lisiere.config.ConfigStore
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.QuickApp
import fr.lisiere.config.WeatherPlace
import fr.lisiere.info.AgendaSource
import fr.lisiere.info.AppUsage
import fr.lisiere.info.ScreenTimeSource
import fr.lisiere.info.WeatherSource
import fr.lisiere.system.NotificationService
import fr.lisiere.system.PendingWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface Page {
    data object Home : Page
    data class Letter(val letter: Char) : Page
    data object Search : Page
    data object Settings : Page
    data object WidgetPicker : Page
}

/** Le panneau ouvert en bas de l'écran. */
sealed interface Sheet {
    data class AppMenu(val app: String) : Sheet
    data class FolderChoice(val app: String) : Sheet
    data class FolderMenu(val folder: String) : Sheet
    data class FolderContent(val folder: String) : Sheet

    /** [usage] est connu si le temps d'écran est autorisé ; [limit] n'est là que si elle est dépassée. */
    data class Pause(val app: String, val usage: AppUsage?, val limit: Int?) : Sheet
    data class Limit(val app: String) : Sheet
    data object ScreenTime : Sheet
    data object Calendars : Sheet

    /** [thenOpen] : on voulait ouvrir l'appli, pas seulement changer de choix. */
    data class QuickChoice(val use: QuickApp, val thenOpen: Boolean) : Sheet
    data class WidgetMenu(val widget: Int) : Sheet
    data class Messages(val app: String) : Sheet
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val store = ConfigStore(application)
    val repository = AppRepository(application, viewModelScope)

    val agenda = AgendaSource(application)
    val weather = WeatherSource(application)
    val screenTime = ScreenTimeSource(application)
    val pendingWidget = PendingWidget()

    private val _usage = MutableStateFlow<Map<String, AppUsage>>(emptyMap())

    /** Le temps passé aujourd'hui dans chaque appli, par nom de paquet. */
    val usage: StateFlow<Map<String, AppUsage>> = _usage.asStateFlow()

    val config: StateFlow<LauncherConfig> = store.config
    val catalog: StateFlow<Catalog> = combine(repository.apps.filterNotNull(), store.config, ::Catalog)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Catalog(emptyList(), store.config.value))

    var page by mutableStateOf<Page>(Page.Home)
        private set
    var sheet by mutableStateOf<Sheet?>(null)
        private set

    init {
        viewModelScope.launch {
            combine(repository.apps.filterNotNull(), store.config.map { it.iconPack }.distinctUntilChanged()) { _, pack -> pack }.collectLatest(repository::usePack)
        }
        warmIcons()
        if (store.config.value.favorites == null) {
            viewModelScope.launch {
                val suggested = repository.suggestedFavorites(repository.apps.filterNotNull().first())
                store.update { if (it.favorites == null) it.copy(favorites = suggested) else it }
            }
        }
    }

    /** Charge les icônes d'avance : elles sont déjà là quand le doigt parcourt l'alphabet. */
    private fun warmIcons() = viewModelScope.launch {
        combine(catalog, store.config.map { it.icons }.distinctUntilChanged(), repository.pack.filterNotNull()) { catalog, style, _ -> catalog to style }.collectLatest { (catalog, style) ->
            if (style != IconStyle.NONE) catalog.apps.forEach { repository.icon(it.entry, mono = style == IconStyle.MONO) }
        }
    }

    override fun onCleared() = repository.close()

    fun update(change: (LauncherConfig) -> LauncherConfig) = store.update(change)

    fun show(page: Page) {
        sheet = null
        this.page = page
    }

    fun show(sheet: Sheet) {
        this.sheet = sheet
    }

    fun closeSheet() {
        sheet = null
    }

    /** Ce que fait le geste retour : fermer le panneau, sinon revenir à l'accueil. */
    fun back() = if (sheet != null) closeSheet() else show(Page.Home)

    /** L'écran n'est plus visible : on retrouvera l'accueil, sauf au retour d'un réglage du téléphone. */
    fun onLeft() {
        if (page != Page.Settings) show(Page.Home)
    }

    fun open(app: String) {
        val limit = config.value.limits[app]
        val paused = app in config.value.paused
        if (!paused && limit == null) return launch(app)
        viewModelScope.launch {
            refreshUsage().join()
            val used = catalog.value.app(app)?.let { _usage.value[it.entry.packageName] }
            val passed = limit?.takeIf { used != null && used.minutes >= it }
            if (paused || passed != null) show(Sheet.Pause(app, used, passed)) else launch(app)
        }
    }

    /** L'appli choisie, sinon celle du téléphone, sinon la seule possible ; et s'il y a un doute, on demande. */
    fun open(use: QuickApp) {
        val entries = repository.apps.value ?: return
        val app = config.value.quickApps[use]?.takeIf { catalog.value.app(it) != null }
            ?: repository.defaultFor(use, entries)
            ?: repository.candidatesFor(use, entries).singleOrNull()
        if (app != null) open(app) else show(Sheet.QuickChoice(use, thenOpen = true))
    }

    fun refreshUsage() = viewModelScope.launch { _usage.value = screenTime.today() }

    fun export(): String = ConfigStore.export(config.value)

    /** Remplace les réglages par ceux du fichier ; `false` si ce n'est pas une sauvegarde. */
    fun import(file: String): Boolean {
        val saved = ConfigStore.import(file, config.value) ?: return false

        // Sur un autre téléphone, ces autorisations n'ont pas encore été données.
        fun allowed(permission: String) = getApplication<Application>().checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        update {
            saved.copy(
                agenda = saved.agenda && allowed(Manifest.permission.READ_CALENDAR),
                weather = saved.weather.takeUnless { it == WeatherPlace.POSITION && !allowed(Manifest.permission.ACCESS_COARSE_LOCATION) } ?: WeatherPlace.NONE,
            )
        }
        return true
    }

    fun launch(app: String) {
        // Lisière figure dans sa propre liste : l'y toucher ouvre ses réglages.
        if (catalog.value.app(app)?.entry?.packageName == getApplication<Application>().packageName) return show(Page.Settings)
        closeSheet()
        report(repository.launch(app))
    }

    fun showInfo(app: String) {
        closeSheet()
        report(repository.showInfo(app))
    }

    fun uninstall(app: String) {
        closeSheet()
        report(repository.uninstall(app))
    }

    fun createFolder(name: String, app: String) {
        if (name.isBlank()) return
        update { it.createFolder("folder:${UUID.randomUUID()}", name, app) }
        show(Page.Home)
    }

    /** Hors de la portée de l'écran : quitter l'accueil ou changer de minute n'interrompt pas la requête. */
    fun refreshWeather() {
        viewModelScope.launch { weather.refresh(config.value) }
    }

    /** Ouvre le lecteur qui joue, en passant par la liste : il peut demander confirmation comme une autre appli. */
    fun openPlayer(packageName: String) {
        catalog.value.apps.firstOrNull { it.entry.packageName == packageName }?.let { open(it.id) }
    }

    fun openMessage(key: String) {
        closeSheet()
        report(NotificationService.open(key))
    }

    fun reply(key: String, text: String) {
        if (text.isBlank()) return
        val sent = NotificationService.reply(key, text.trim())
        if (sent) closeSheet()
        report(sent, R.string.reply_failed)
    }

    private fun report(success: Boolean, @StringRes failure: Int = R.string.launch_failed) {
        if (!success) Toast.makeText(getApplication(), failure, Toast.LENGTH_SHORT).show()
    }
}
