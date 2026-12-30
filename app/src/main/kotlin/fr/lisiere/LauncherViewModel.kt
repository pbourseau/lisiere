package fr.lisiere

import android.Manifest
import android.app.Application
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.AlarmClock
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.lisiere.apps.AppRepository
import fr.lisiere.apps.AppShortcut
import fr.lisiere.apps.Catalog
import fr.lisiere.config.ConfigStore
import fr.lisiere.config.DoubleTap
import fr.lisiere.config.HomeShortcut
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Profile
import fr.lisiere.config.QuickApp
import fr.lisiere.config.Side
import fr.lisiere.config.Slot
import fr.lisiere.config.WeatherPlace
import fr.lisiere.config.packageOf
import fr.lisiere.info.AgendaSource
import fr.lisiere.info.AppUsage
import fr.lisiere.info.Contact
import fr.lisiere.info.ContactSource
import fr.lisiere.info.DayLimit
import fr.lisiere.info.Destination
import fr.lisiere.info.ScreenTimeSource
import fr.lisiere.info.WeatherSource
import fr.lisiere.info.dayLimitOf
import fr.lisiere.info.destinations
import fr.lisiere.system.LockService
import fr.lisiere.system.NotificationService
import fr.lisiere.system.PendingWidget
import fr.lisiere.system.openNotificationShade
import fr.lisiere.system.writeBackup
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
import java.time.LocalDateTime
import java.util.UUID

sealed interface Page {
    data object Home : Page
    data class Letter(val letter: Char) : Page
    data object Search : Page
    data object Settings : Page
    data class Topic(val topic: SettingsTopic) : Page
    data object WidgetPicker : Page

    /** La présentation du premier lancement. */
    data object Welcome : Page
}

/** Les sujets du sommaire des réglages. */
enum class SettingsTopic { LOOK, HOME, PROFILES, WEATHER, DEPARTURE, SCREEN_TIME, LIMITS, SEARCH, GESTURES, HIDDEN, BACKUP }

/** Ce qu'on veut faire en ouvrant une appli. */
sealed interface Goal {
    data object Open : Goal
    data class Shortcut(val id: String) : Goal
    data class Directions(val address: String) : Goal
}

/** Le panneau ouvert en bas de l'écran. */
sealed interface Sheet {
    data class AppMenu(val app: String) : Sheet
    data class FolderChoice(val app: String) : Sheet
    data class FolderMenu(val folder: String) : Sheet
    data class FolderContent(val folder: String) : Sheet

    /**
     * [usage] est connu si le temps d'écran est autorisé ; [limit], celle du jour, et [session], les minutes par
     * ouverture, ne sont là que si elles sont dépassées. [asked] distingue deux demandes identiques.
     */
    data class Pause(val app: String, val goal: Goal, val usage: AppUsage?, val limit: DayLimit?, val session: Int?, val focusUntil: Long? = null, val asked: Long = SystemClock.elapsedRealtime()) : Sheet
    data class Limit(val app: String) : Sheet
    data class Session(val app: String) : Sheet
    data class FolderLimit(val folder: String) : Sheet
    data class ShortcutMenu(val shortcut: String) : Sheet

    /** Rang de la plage à modifier ; `null` pour en ajouter une. Pareil pour [ProfileMenu]. */
    data class PauseSlot(val index: Int?) : Sheet
    data class ProfileMenu(val profile: String?) : Sheet
    data object DoubleTapChoice : Sheet
    data object Focus : Sheet
    data object FocusApps : Sheet
    data object Notes : Sheet
    data object PauseSeconds : Sheet
    data object ScreenTime : Sheet
    data object Calendars : Sheet

    /** [goal] : ce qu'on fera de l'appli une fois choisie ; `null` si on veut seulement changer de choix. */
    data class QuickChoice(val use: QuickApp, val goal: Goal?) : Sheet
    data class SwipeChoice(val side: Side) : Sheet
    data class Departure(val destinations: List<Destination>) : Sheet
    data class WidgetMenu(val widget: Int) : Sheet
    data class Messages(val app: String) : Sheet
}

const val BACKUP_EVERY = 7 * 24 * 3_600_000L

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val store = ConfigStore.of(application)
    val repository = AppRepository(application, viewModelScope)

    val agenda = AgendaSource(application)
    val weather = WeatherSource(application)
    val screenTime = ScreenTimeSource(application)
    val contacts = ContactSource(application)
    val pendingWidget = PendingWidget()

    private val _usage = MutableStateFlow<Map<String, AppUsage>>(emptyMap())

    /** Le temps passé aujourd'hui dans chaque appli, par nom de paquet. */
    val usage: StateFlow<Map<String, AppUsage>> = _usage.asStateFlow()

    /** Le profil dont on voit les favoris, et celui qu'on a choisi de modifier hors de ses heures. */
    private var profile: String? = store.config.value.profileAt(LocalDateTime.now())
    private var edited: String? = null

    private val _config = MutableStateFlow(store.config.value.during(profile))

    /** Les réglages du moment : les favoris sont ceux du profil en cours. */
    val config: StateFlow<LauncherConfig> = _config.asStateFlow()
    val catalog: StateFlow<Catalog> = combine(repository.apps.filterNotNull(), config, ::Catalog)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Catalog(emptyList(), config.value))

    /** La présentation du premier lancement ne se quitte que par ses boutons ; revue depuis les réglages, comme une autre page. */
    private var firstRun = store.config.value.favorites == null

    var page by mutableStateOf(if (firstRun) Page.Welcome else Page.Home)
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
                sync()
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

    fun update(change: (LauncherConfig) -> LauncherConfig) {
        store.update { it.changeDuring(profile, change) }
        sync()
    }

    private fun sync() {
        _config.value = store.config.value.during(profile)
    }

    /** D'où l'on a ouvert le choix d'un widget : l'accueil ou les réglages. */
    private var beforePicker: Page = Page.Home

    fun show(page: Page) {
        sheet = null
        if (page == Page.WidgetPicker) beforePicker = this.page
        this.page = page
    }

    fun show(sheet: Sheet) {
        this.sheet = sheet
    }

    fun endWelcome() {
        firstRun = false
        show(Page.Home)
    }

    fun closeSheet() {
        sheet = null
    }

    /** Ce que fait le geste retour : revenir au menu de l'appli, fermer le panneau, sinon remonter vers l'accueil. */
    fun back() = when (val current = sheet) {
        null -> show(
            when (page) {
                is Page.Topic -> Page.Settings
                Page.WidgetPicker -> beforePicker
                Page.Welcome -> if (firstRun) Page.Welcome else Page.Settings
                else -> Page.Home
            },
        )
        is Sheet.Limit -> show(Sheet.AppMenu(current.app))
        Sheet.FocusApps -> show(Sheet.Focus)
        is Sheet.FolderLimit -> show(Sheet.FolderMenu(current.folder))
        is Sheet.Session -> show(Sheet.AppMenu(current.app))
        is Sheet.FolderChoice -> show(Sheet.AppMenu(current.app))
        else -> closeSheet()
    }

    /** L'écran n'est plus visible : on retrouvera l'accueil, sauf au retour d'un réglage du téléphone. */
    fun onLeft() {
        edited = null
        when (page) {
            Page.Settings, Page.Welcome -> Unit
            // On redemandera l'empreinte.
            Page.Topic(SettingsTopic.HIDDEN) -> if (config.value.lockHidden) show(Page.Settings)
            is Page.Topic -> Unit
            else -> show(Page.Home)
        }
    }

    fun open(app: String, goal: Goal = Goal.Open) {
        val config = store.config.value
        val name = packageOf(app)
        if (name == getApplication<Application>().packageName) return launch(app)
        // Android ne dit rien du temps passé dans le profil professionnel.
        val work = catalog.value.app(app)?.entry?.work == true
        val session = config.sessions[app]?.minutes?.takeIf { !work && LockService.isOver(name) }
        val asks = config.asksToOpen(app, LocalDateTime.now())
        if (!asks && session == null && (work || dayLimitOf(name, config, emptyMap()) == null)) return launch(app, goal)
        viewModelScope.launch {
            val pause = pauseFor(app, goal, session)
            if (asks || session != null || (!work && pause.limit != null)) show(pause) else launch(app, goal)
        }
    }

    private suspend fun pauseFor(app: String, goal: Goal, session: Int?): Sheet.Pause {
        refreshUsage().join()
        val passed = dayLimitOf(packageOf(app), store.config.value, _usage.value)?.takeIf { it.left <= 0 }
        val focus = store.config.value.takeIf { it.focusAt(LocalDateTime.now()) && app !in it.focusApps }?.focusUntil
        return Sheet.Pause(app, goal, _usage.value[packageOf(app)], passed, session, focus)
    }

    /** L'utilisateur ouvre l'appli malgré tout : le temps par ouverture repart de zéro, la limite du jour attend la prochaine. */
    fun confirm(pause: Sheet.Pause) {
        val name = packageOf(pause.app)
        if (pause.session != null) LockService.restart(name)
        if (pause.limit != null) LockService.grant(name)
        launch(pause.app, pause.goal)
    }

    /** Retour à l'accueil, voulu ou parce que le temps d'une appli est écoulé. [context] parle la langue choisie pour Lisière. */
    fun onHome(context: Context) {
        if (!firstRun) show(Page.Home)
        val ended = LockService.takeEnded() ?: return
        viewModelScope.launch {
            if (ended.close) {
                val name = catalog.first { it.app(ended.app) != null }.app(ended.app)?.name
                Toast.makeText(context, context.getString(R.string.session_closed, name, ended.minutes), Toast.LENGTH_LONG).show()
            } else {
                show(pauseFor(ended.app, Goal.Open, ended.minutes.takeIf { !ended.daily }))
            }
        }
    }

    /** Ce que l'utilisateur a choisi pour le double tap. */
    fun doubleTap() {
        val config = config.value
        when (config.doubleTap) {
            DoubleTap.LOCK -> LockService.lock()
            DoubleTap.SEARCH -> show(Page.Search)
            DoubleTap.FOCUS -> show(Sheet.Focus)
            DoubleTap.APP -> config.doubleTapApp?.takeIf { catalog.value.app(it) != null }?.let { open(it) }
            DoubleTap.NOTHING -> Unit
        }
    }

    /** Jusqu'à la fin d'une minute, pour finir en même temps que l'horloge change. */
    fun startFocus(minutes: Int) {
        val end = (System.currentTimeMillis() / 60_000 + minutes) * 60_000
        update { it.copy(focusUntil = end, focusMinutes = minutes) }
        refreshProfile()
        show(Page.Home)
    }

    fun stopFocus() {
        update { it.copy(focusUntil = 0) }
        refreshProfile()
        show(Page.Home)
    }

    fun startTimer(seconds: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = runCatching { getApplication<Application>().startActivity(intent) }.isSuccess
        if (started) show(Page.Home)
        report(started, R.string.timer_failed)
    }

    /** Une fois par semaine, quand on passe par l'accueil : aucun travail en arrière-plan. */
    fun backUpIfDue() {
        val config = store.config.value
        val folder = config.backupFolder ?: return
        val now = System.currentTimeMillis()
        if (now - config.backupAt < BACKUP_EVERY || backingUp) return
        backingUp = true
        viewModelScope.launch {
            if (writeBackup(getApplication(), folder.toUri(), export())) update { it.copy(backupAt = now) }
            backingUp = false
        }
    }

    private var backingUp = false

    /** Pose le raccourci sur l'accueil, ou l'en retire. */
    fun toggleShortcut(app: String, shortcut: AppShortcut) {
        update { it.toggleShortcut(HomeShortcut("shortcut:$app#${shortcut.id}", app, shortcut.id, shortcut.label)) }
        repository.keepShortcuts(app, store.config.value.shortcuts.filter { it.app == app }.map { it.shortcut })
    }

    /** Les favoris suivent l'heure, sauf si l'on modifie ceux d'un autre moment. */
    fun refreshProfile() {
        profile = edited ?: store.config.value.profileAt(LocalDateTime.now())
        sync()
    }

    /** Montre les favoris de ce profil hors de ses heures, jusqu'à ce qu'on quitte l'accueil. */
    fun editProfile(id: String) {
        edited = id
        refreshProfile()
        show(Page.Home)
    }

    fun saveProfile(id: String?, name: String, slot: Slot) {
        update { config ->
            if (id == null) {
                config.copy(profiles = config.profiles + Profile("profile:${UUID.randomUUID()}", name.trim(), slot, config.favorites.orEmpty()))
            } else {
                config.copy(profiles = config.profiles.map { if (it.id == id) it.copy(name = name.trim(), slot = slot) else it })
            }
        }
        closeSheet()
        refreshProfile()
    }

    fun deleteProfile(id: String) {
        update { config -> config.copy(profiles = config.profiles.filter { it.id != id }) }
        closeSheet()
        refreshProfile()
    }

    /** L'appli choisie, sinon celle du téléphone, sinon la seule possible ; et s'il y a un doute, on demande. */
    fun open(use: QuickApp, goal: Goal = Goal.Open) {
        val entries = repository.apps.value ?: return
        val app = config.value.quickApps[use]?.takeIf { catalog.value.app(it) != null }
            ?: repository.defaultFor(use, entries)
            ?: repository.candidatesFor(use, entries).singleOrNull()
        if (app != null) open(app, goal) else show(Sheet.QuickChoice(use, goal))
    }

    /** Propose les rendez-vous proches qui ont une adresse et les lieux habituels ; sans rien à proposer, ouvre la navigation. */
    fun depart() {
        viewModelScope.launch {
            val config = config.value
            val events = if (config.agenda) agenda.events(config.calendars).first() else emptyList()
            val destinations = destinations(events, LocalDateTime.now())
            if (destinations.isEmpty() && config.homeAddress.isBlank() && config.workAddress.isBlank()) open(QuickApp.NAVIGATION) else show(Sheet.Departure(destinations))
        }
    }

    /** Balayer l'accueil de côté ouvre l'appli choisie, s'il y en a une. */
    fun swipe(side: Side) {
        config.value.swipe(side)?.takeIf { catalog.value.app(it) != null }?.let { open(it) }
    }

    fun openNotifications() = report(openNotificationShade(getApplication()), R.string.notifications_failed)

    fun open(contact: Contact) = report(contacts.open(contact))

    /** Rien ne part avant ce toucher : la recherche est confiée à l'appli que le téléphone a pour cela. */
    fun searchWeb(text: String) {
        fun start(intent: Intent) = runCatching { getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        report(
            start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)) ||
                start(Intent(Intent.ACTION_VIEW, "https://duckduckgo.com/?q=${Uri.encode(text)}".toUri())),
        )
    }

    fun refreshUsage() = viewModelScope.launch { _usage.value = screenTime.today() }

    fun export(): String = ConfigStore.export(store.config.value)

    /** Remplace les réglages par ceux du fichier ; `false` si ce n'est pas une sauvegarde. */
    fun import(file: String): Boolean {
        val saved = ConfigStore.import(file, store.config.value) ?: return false

        // Sur un autre téléphone, ces autorisations n'ont pas encore été données.
        fun allowed(permission: String) = getApplication<Application>().checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        // Une sauvegarde remplace tout, sans passer par le profil en cours.
        store.update {
            saved.copy(
                agenda = saved.agenda && allowed(Manifest.permission.READ_CALENDAR),
                searchContacts = saved.searchContacts && allowed(Manifest.permission.READ_CONTACTS),
                weather = saved.weather.takeUnless { it == WeatherPlace.POSITION && !allowed(Manifest.permission.ACCESS_COARSE_LOCATION) } ?: WeatherPlace.NONE,
            )
        }
        refreshProfile()
        return true
    }

    fun launch(app: String, goal: Goal = Goal.Open) {
        // Lisière figure dans sa propre liste : l'y toucher ouvre ses réglages.
        if (catalog.value.app(app)?.entry?.packageName == getApplication<Application>().packageName) return show(Page.Settings)
        closeSheet()
        report(
            when (goal) {
                Goal.Open -> repository.launch(app)
                is Goal.Shortcut -> repository.launchShortcut(app, goal.id)
                // Une appli qui ne prend pas d'adresse s'ouvre quand même.
                is Goal.Directions -> repository.navigate(app, goal.address) || repository.launch(app)
            },
        )
    }

    fun hide(app: String) {
        update { it.hide(app) }
        closeSheet()
        Toast.makeText(getApplication(), R.string.hide_done, Toast.LENGTH_LONG).show()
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
        val id = "folder:${UUID.randomUUID()}"
        update { it.createFolder(id, name, app) }
        store.update { it.showFolderEverywhere(id) }
        sync()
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
