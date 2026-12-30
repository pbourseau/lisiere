package fr.lisiere

import android.app.Application
import android.widget.Toast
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
}

/** Le panneau ouvert en bas de l'écran. */
sealed interface Sheet {
    data class AppMenu(val app: String) : Sheet
    data class FolderChoice(val app: String) : Sheet
    data class FolderMenu(val folder: String) : Sheet
    data class FolderContent(val folder: String) : Sheet
    data class Pause(val app: String) : Sheet
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val store = ConfigStore(application)
    val repository = AppRepository(application, viewModelScope)

    val config: StateFlow<LauncherConfig> = store.config
    val catalog: StateFlow<Catalog> = combine(repository.apps.filterNotNull(), store.config, ::Catalog)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Catalog(emptyList(), store.config.value))

    var page by mutableStateOf<Page>(Page.Home)
        private set
    var sheet by mutableStateOf<Sheet?>(null)
        private set

    init {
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
        combine(catalog, store.config.map { it.icons }.distinctUntilChanged(), ::Pair).collectLatest { (catalog, style) ->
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
        if (app in config.value.paused) show(Sheet.Pause(app)) else launch(app)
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

    private fun report(success: Boolean) {
        if (!success) Toast.makeText(getApplication(), R.string.launch_failed, Toast.LENGTH_SHORT).show()
    }
}
