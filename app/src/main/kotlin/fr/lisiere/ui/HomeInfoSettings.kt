package fr.lisiere.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.config.City
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.QuickApp
import fr.lisiere.config.WeatherPlace
import fr.lisiere.system.NotificationService
import kotlinx.coroutines.launch

/** Ce que l'accueil montre en plus des applis, avec les autorisations que cela demande. */
@Composable
fun HomeSettings(viewModel: LauncherViewModel, config: LauncherConfig) {
    val context = LocalContext.current
    val askAgenda = permissionAsker(Manifest.permission.READ_CALENDAR) { viewModel.update { it.copy(agenda = true) } }
    SheetCard {
        Toggle(stringResource(R.string.show_agenda), config.agenda) { on -> if (on) askAgenda.ask() else viewModel.update { it.copy(agenda = false) } }
        if (config.agenda) SheetRow(stringResource(R.string.calendars_choose), { viewModel.show(Sheet.Calendars) }) { Chevron() }
    }
    if (askAgenda.denied) Denied()
    SheetCard {
        Toggle(stringResource(R.string.show_alarm), config.alarm) { on -> viewModel.update { it.copy(alarm = on) } }
        Toggle(stringResource(R.string.show_notes), config.showNotes) { on -> viewModel.update { it.copy(showNotes = on) } }
        Toggle(stringResource(R.string.show_messages), config.messages) { on -> viewModel.update { it.copy(messages = on) } }
        Toggle(stringResource(R.string.show_music), config.music) { on -> viewModel.update { it.copy(music = on) } }
    }
    if (!notificationsAllowed() && (config.messages || config.music)) {
        Hint(stringResource(R.string.notification_access), PanelAlert)
        SheetButton(stringResource(R.string.notification_access_open), strong = true) { openNotificationAccess(context) }
    }
    SheetCard {
        SheetRow(stringResource(R.string.widget_add), { viewModel.show(Page.WidgetPicker) }) { Chevron() }
    }
    Hint(stringResource(R.string.widgets_hint))
    Profiles(viewModel, config)
}

@Composable
fun WeatherSettings(viewModel: LauncherViewModel, config: LauncherConfig) {
    val askPosition = permissionAsker(Manifest.permission.ACCESS_COARSE_LOCATION) { viewModel.update { it.copy(weather = WeatherPlace.POSITION) } }
    SheetCard {
        Choice(
            null,
            listOf(WeatherPlace.NONE to R.string.weather_none, WeatherPlace.CITY to R.string.weather_city, WeatherPlace.POSITION to R.string.weather_position).named(),
            config.weather,
        ) { place -> if (place == WeatherPlace.POSITION) askPosition.ask() else viewModel.update { it.copy(weather = place) } }
    }
    if (askPosition.denied) Denied()
    if (config.weather == WeatherPlace.CITY) CityChoice(viewModel, config.city)
    if (config.weather != WeatherPlace.NONE) SheetCard { Toggle(stringResource(R.string.forecast_show), config.forecast) { on -> viewModel.update { it.copy(forecast = on) } } }
    Hint(stringResource(R.string.weather_credit))
}

@Composable
fun SearchSettings(viewModel: LauncherViewModel, config: LauncherConfig) {
    val askContacts = permissionAsker(Manifest.permission.READ_CONTACTS) { viewModel.update { it.copy(searchContacts = true) } }
    SheetCard {
        Toggle(stringResource(R.string.search_only_match), config.openOnlyMatch) { on -> viewModel.update { it.copy(openOnlyMatch = on) } }
        Toggle(stringResource(R.string.search_contacts), config.searchContacts) { on -> if (on) askContacts.ask() else viewModel.update { it.copy(searchContacts = false) } }
    }
    if (askContacts.denied) Denied()
    Hint(stringResource(R.string.search_hint))
}

@Composable
fun DepartureSettings(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Hint(stringResource(R.string.departure_text))
    SheetCard {
        AddressField(R.string.place_home, config.homeAddress) { address -> viewModel.update { it.copy(homeAddress = address) } }
        AddressField(R.string.place_work, config.workAddress) { address -> viewModel.update { it.copy(workAddress = address) } }
    }
    SheetCard {
        val app = config.quickApps[QuickApp.NAVIGATION]?.let(catalog::app)
        SheetRow(stringResource(R.string.departure_app), { viewModel.show(Sheet.QuickChoice(QuickApp.NAVIGATION, goal = null)) }) {
            Text(app?.name ?: stringResource(R.string.departure_app_none), fontSize = 15.sp, color = PanelSoft)
            Chevron()
        }
    }
}

/** Suit l'accès aux notifications, qui se donne hors de Lisière. */
@Composable
fun notificationsAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationService.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationService.allowed(context) }
    return allowed
}

/** Enregistre au fil de la saisie : rien à valider. */
@Composable
private fun AddressField(name: Int, saved: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var address by remember { mutableStateOf(saved) }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(name), fontSize = 17.sp)
        InputBox(
            address,
            {
                address = it
                onChange(it.trim())
            },
            stringResource(R.string.address_hint),
            ImeAction.Done,
        ) { focus.clearFocus() }
    }
}

private class PermissionAsker(val denied: Boolean, val ask: () -> Unit)

@Composable
private fun permissionAsker(permission: String, onGranted: () -> Unit): PermissionAsker {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) onGranted()
    }
    return PermissionAsker(denied) {
        if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) onGranted() else request.launch(permission)
    }
}

@Composable
private fun Denied() {
    val context = LocalContext.current
    Hint(stringResource(R.string.permission_denied), PanelAlert)
    SheetButton(stringResource(R.string.app_info)) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}

fun openNotificationAccess(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 30) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, NotificationService.component(context).flattenToString())
    } else {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
    context.startActivity(intent)
}

@Composable
private fun CityChoice(viewModel: LauncherViewModel, city: City?) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var name by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<City>>(emptyList()) }
    var problem by remember { mutableStateOf<Int?>(null) }

    fun search() {
        if (name.isBlank()) return
        focus.clearFocus()
        scope.launch {
            val cities = viewModel.weather.cities(name.trim())
            found = cities.orEmpty()
            problem = when {
                cities == null -> R.string.city_failed
                cities.isEmpty() -> R.string.city_not_found
                else -> null
            }
        }
    }

    SheetCard {
        if (city != null) SheetRow(city.name, detail = city.region, selected = true) { Check() }
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            InputBox(name, { name = it }, stringResource(R.string.city_search), ImeAction.Search, onAction = ::search)
        }
        found.forEach { option ->
            SheetRow(option.name, {
                viewModel.update { it.copy(city = option) }
                name = ""
                found = emptyList()
            }, option.region)
        }
    }
    if (name.isNotBlank() && found.isEmpty()) SheetButton(stringResource(R.string.city_find), strong = true, onClick = ::search)
    problem?.let { Hint(stringResource(it), PanelAlert) }
}

@Composable
fun Toggle(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 52.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f).padding(end = 12.dp), fontSize = 17.sp, lineHeight = 22.sp)
        Switch(
            on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = PanelStrong, checkedThumbColor = Panel, uncheckedTrackColor = PanelButton, uncheckedThumbColor = PanelInk, uncheckedBorderColor = PanelInk),
        )
    }
}
