package fr.lisiere.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.SettingsTopic
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.config.DoubleTap
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Side
import fr.lisiere.config.WeatherPlace
import fr.lisiere.system.LockService
import fr.lisiere.system.canLock
import fr.lisiere.system.unlock

/** Le sommaire des réglages, ou l'un de ses sujets. */
@Composable
fun SettingsPage(topic: SettingsTopic?, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    // Gardé pendant qu'on visite un sujet, pour retrouver le sommaire au même endroit.
    val summaryScroll = rememberScrollState()
    val scroll = if (topic == null) summaryScroll else key(topic) { rememberScrollState() }
    LightPage {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageTitle(stringResource(topic?.let(::titleOf) ?: R.string.settings)) { viewModel.back() }
            when (topic) {
                null -> Summary(viewModel, catalog, config, isDefault, onSetDefault)
                SettingsTopic.LOOK -> LookSettings(viewModel, catalog, config)
                SettingsTopic.HOME -> HomeSettings(viewModel, config)
                SettingsTopic.WEATHER -> WeatherSettings(viewModel, config)
                SettingsTopic.DEPARTURE -> DepartureSettings(viewModel, catalog, config)
                SettingsTopic.SCREEN_TIME -> ScreenTimeSettings(viewModel, catalog, config)
                SettingsTopic.LIMITS -> LimitSettings(viewModel, catalog, config)
                SettingsTopic.PROFILES -> Profiles(viewModel, config)
                SettingsTopic.SEARCH -> SearchSettings(viewModel, config)
                SettingsTopic.GESTURES -> GestureSettings(viewModel, catalog, config)
                SettingsTopic.HIDDEN -> HiddenApps(viewModel, catalog, config)
                SettingsTopic.BACKUP -> BackupSettings(viewModel, config)
            }
        }
    }
}

/** Une page entière aux couleurs des panneaux. */
@Composable
fun LightPage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Panel).safeDrawingPadding()) {
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = PanelInk), content = content)
    }
}

@Composable
fun PageTitle(text: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(R.drawable.ic_back, stringResource(R.string.back), onClick = onBack)
        Text(text, Modifier.padding(start = 6.dp), fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    }
}

@StringRes
private fun titleOf(topic: SettingsTopic) = when (topic) {
    SettingsTopic.LOOK -> R.string.setting_look
    SettingsTopic.HOME -> R.string.setting_home
    SettingsTopic.WEATHER -> R.string.setting_weather
    SettingsTopic.DEPARTURE -> R.string.departure
    SettingsTopic.SCREEN_TIME -> R.string.setting_screen_time
    SettingsTopic.LIMITS -> R.string.setting_limits
    SettingsTopic.PROFILES -> R.string.profiles
    SettingsTopic.SEARCH -> R.string.search_topic
    SettingsTopic.GESTURES -> R.string.setting_gestures
    SettingsTopic.HIDDEN -> R.string.setting_hidden_apps
    SettingsTopic.BACKUP -> R.string.setting_backup
}

/** Chaque ligne dit déjà où en est son sujet : on n'ouvre que ce qu'on veut changer. */
@Composable
private fun Summary(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val title = stringResource(R.string.setting_hidden_apps)

    @Composable
    fun Line(topic: SettingsTopic, @DrawableRes icon: Int, summary: String) {
        SheetRow(stringResource(titleOf(topic)), { if (topic == SettingsTopic.HIDDEN && config.lockHidden && activity != null) unlock(activity, title) { viewModel.show(Page.Topic(topic)) } else viewModel.show(Page.Topic(topic)) }, summary, mark = { TopicIcon(icon) }) { Chevron() }
    }

    @Composable
    fun listed(@StringRes none: Int, vararg parts: Pair<Boolean, Int>) = parts.filter { it.first }.map { stringResource(it.second) }.joinToString(", ").ifEmpty { stringResource(none) }.replaceFirstChar { it.uppercase() }

    if (!isDefault) SheetButton(stringResource(R.string.set_default), strong = true, onClick = onSetDefault)
    Subtitle(R.string.group_home)
    SheetCard {
        Line(SettingsTopic.LOOK, R.drawable.ic_palette, "${stringResource(nameOf(config.background))}, ${stringResource(R.string.summary_font, nameOf(config.font))}")
        Line(
            SettingsTopic.HOME,
            R.drawable.ic_home,
            if (!notificationsAllowed() && (config.messages || config.music)) {
                stringResource(R.string.summary_notifications)
            } else {
                listed(R.string.summary_home, config.agenda to R.string.summary_agenda, config.messages to R.string.summary_messages, config.music to R.string.summary_music, config.widgets.isNotEmpty() to R.string.summary_widgets)
            },
        )
        Line(SettingsTopic.PROFILES, R.drawable.ic_star, config.profiles.joinToString { it.name }.ifEmpty { stringResource(R.string.profiles_none) })
        Line(
            SettingsTopic.WEATHER,
            R.drawable.ic_cloud,
            when (config.weather) {
                WeatherPlace.NONE -> stringResource(R.string.weather_none)
                WeatherPlace.POSITION -> stringResource(R.string.weather_position)
                WeatherPlace.CITY -> config.city?.name ?: stringResource(R.string.summary_city)
            },
        )
        Line(
            SettingsTopic.DEPARTURE,
            R.drawable.ic_navigation,
            listed(R.string.summary_departure, config.agenda to R.string.summary_events, config.homeAddress.isNotBlank() to R.string.place_home, config.workAddress.isNotBlank() to R.string.place_work),
        )
    }
    Subtitle(R.string.group_time)
    SheetCard {
        Line(SettingsTopic.SCREEN_TIME, R.drawable.ic_time, stringResource(if (config.screenTime) R.string.summary_total else R.string.screen_time_summary))
        Line(SettingsTopic.LIMITS, R.drawable.ic_limit, listed(R.string.weather_none, config.hasLimits to R.string.summary_limits, config.paused.isNotEmpty() to R.string.summary_paused))
        SheetRow(stringResource(R.string.focus), { viewModel.show(Sheet.Focus) }, if (config.focusUntil > System.currentTimeMillis()) stringResource(R.string.focus_until, clockTime(config.focusUntil)) else stringResource(R.string.focus_summary), mark = { TopicIcon(R.drawable.ic_focus) }) { Chevron() }
    }
    Subtitle(R.string.group_use)
    SheetCard {
        Line(SettingsTopic.SEARCH, R.drawable.ic_search, stringResource(if (config.searchContacts) R.string.summary_search_contacts else R.string.summary_search))
        Line(SettingsTopic.GESTURES, R.drawable.ic_touch, stringResource(R.string.gestures_summary))
    }
    Subtitle(R.string.group_app)
    SheetCard {
        Line(
            SettingsTopic.HIDDEN,
            R.drawable.ic_hide,
            if (config.lockHidden) {
                stringResource(R.string.hidden_locked)
            } else if (catalog.hidden.isEmpty()) {
                stringResource(R.string.weather_none)
            } else {
                catalog.hidden.joinToString { it.name }
            },
        )
        Line(SettingsTopic.BACKUP, R.drawable.ic_save, stringResource(R.string.summary_backup))
        SheetRow(stringResource(R.string.welcome_again), { viewModel.show(Page.Welcome) }, mark = { TopicIcon(R.drawable.ic_info) }) { Chevron() }
    }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Hint(stringResource(R.string.version, version))
}

@Composable
private fun TopicIcon(@DrawableRes icon: Int) {
    Box(Modifier.size(40.dp).background(PanelButton, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = PanelInk)
    }
}

@Composable
private fun ScreenTimeSettings(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    UsageAccess(viewModel)
    SheetCard {
        Toggle(stringResource(R.string.show_screen_time), config.screenTime) { on -> viewModel.update { it.copy(screenTime = on) } }
    }
    if (viewModel.screenTime.allowed()) ScreenTimeSheet(viewModel, catalog, config.lockHidden)
}

/** Les applis limitées ou à confirmer, puis ce qui vaut pour toutes les confirmations. */
@Composable
private fun LimitSettings(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    if (config.hasLimits) {
        UsageAccess(viewModel)
        ServiceAccess()
    }
    val watched = (config.limits.keys + config.sessions.keys + config.paused).mapNotNull(catalog::app).filter { !config.lockHidden || it.id !in config.hidden }.sortedBy { it.name.lowercase() }
    val folders = config.folders.filter { it.limit != null }
    if (watched.isNotEmpty() || folders.isNotEmpty()) {
        SheetCard {
            folders.forEach { folder ->
                SheetRow(folder.name, { viewModel.show(Sheet.FolderMenu(folder.id)) }, stringResource(R.string.watched_limit, durationOf(folder.limit ?: 0)), mark = { FolderIcon(PanelStrong, PanelOnStrong) }) { Chevron() }
            }
            watched.forEach { app ->
                val details = listOfNotNull(
                    config.limits[app.id]?.let { stringResource(R.string.watched_limit, durationOf(it)) },
                    config.sessions[app.id]?.let { stringResource(R.string.watched_session, durationOf(it.minutes)) },
                    if (app.id in config.paused) stringResource(R.string.watched_paused) else null,
                )
                SheetRow(nameOf(app), { viewModel.show(Sheet.AppMenu(app.id)) }, details.joinToString(", "), mark = { AppIcon(app, mono = false, viewModel.repository) }) { Chevron() }
            }
        }
    }
    Hint(stringResource(R.string.watched_hint))
    SheetCard {
        SheetRow(stringResource(R.string.pause_seconds), { viewModel.show(Sheet.PauseSeconds) }) {
            Text(stringResource(R.string.duration_seconds, config.pauseSeconds), fontSize = 15.sp, color = PanelSoft)
            Chevron()
        }
    }
    PauseSlots(viewModel, config)
}

@Composable
private fun GestureSettings(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    val context = LocalContext.current
    val lockActive by LockService.active.collectAsStateWithLifecycle()
    SheetCard {
        Toggle(stringResource(R.string.swipe_down), config.swipeDown) { on -> viewModel.update { it.copy(swipeDown = on) } }
        listOf(Side.LEFT to R.string.swipe_left, Side.RIGHT to R.string.swipe_right).forEach { (side, name) ->
            SheetRow(stringResource(name), { viewModel.show(Sheet.SwipeChoice(side)) }) {
                Text(config.swipe(side)?.let(catalog::app)?.name ?: stringResource(R.string.swipe_nothing), Modifier.widthIn(max = 130.dp), fontSize = 15.sp, color = PanelSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Chevron()
            }
        }
    }
    SheetCard {
        SheetRow(stringResource(R.string.double_tap), { viewModel.show(Sheet.DoubleTapChoice) }) {
            val action = when (config.doubleTap) {
                DoubleTap.LOCK -> stringResource(R.string.double_tap_lock)
                DoubleTap.SEARCH -> stringResource(R.string.double_tap_search)
                DoubleTap.FOCUS -> stringResource(R.string.focus)
                DoubleTap.APP -> config.doubleTapApp?.let(catalog::app)?.name ?: stringResource(R.string.swipe_nothing)
                DoubleTap.NOTHING -> stringResource(R.string.swipe_nothing)
            }
            Text(action, Modifier.widthIn(max = 160.dp), fontSize = 15.sp, color = PanelSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Chevron()
        }
    }
    if (config.doubleTap == DoubleTap.LOCK && !lockActive) {
        Hint(stringResource(R.string.lock_explanation), PanelAlert)
        SheetButton(stringResource(R.string.service_access_open)) { openAccessibility(context) }
    }
}

fun openAccessibility(context: Context) = context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

@Composable
private fun HiddenApps(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    val context = LocalContext.current
    SheetCard {
        Toggle(stringResource(R.string.hidden_lock), config.lockHidden) { on ->
            if (!on || canLock(context)) viewModel.update { it.copy(lockHidden = on) } else Toast.makeText(context, R.string.hidden_lock_missing, Toast.LENGTH_LONG).show()
        }
    }
    if (catalog.hidden.isNotEmpty()) {
        SheetCard {
            catalog.hidden.forEach { app ->
                SheetRow(nameOf(app), { viewModel.open(app.id) }, mark = { AppIcon(app, mono = false, viewModel.repository) }) {
                    PillButton(stringResource(R.string.show_again), PanelButton, PanelInk) { viewModel.update { it.show(app.id) } }
                }
            }
        }
    }
    Hint(stringResource(R.string.hidden_apps_none))
}

@Composable
fun <T> List<Pair<T, Int>>.named(): List<Pair<T, String>> = map { (value, name) -> value to stringResource(name) }

@Composable
fun Subtitle(@StringRes text: Int) {
    Text(stringResource(text), Modifier.padding(start = 14.dp, top = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
}

/** Une explication, hors des cartes. */
@Composable
fun Hint(text: String, color: Color = PanelSoft) {
    Text(text, Modifier.padding(horizontal = 14.dp), color = color, fontSize = 14.sp, lineHeight = 20.sp)
}
