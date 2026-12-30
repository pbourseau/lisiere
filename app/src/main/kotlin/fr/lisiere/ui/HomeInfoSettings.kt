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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.config.City
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.WeatherPlace
import fr.lisiere.system.NotificationService
import kotlinx.coroutines.launch

/** Ce que l'accueil montre en plus des applis, avec les autorisations que cela demande. */
@Composable
fun HomeInfoSettings(viewModel: LauncherViewModel, config: LauncherConfig) {
    val context = LocalContext.current
    val askPosition = permissionAsker(Manifest.permission.ACCESS_COARSE_LOCATION) { viewModel.update { it.copy(weather = WeatherPlace.POSITION) } }
    val askAgenda = permissionAsker(Manifest.permission.READ_CALENDAR) { viewModel.update { it.copy(agenda = true) } }

    Choice(
        R.string.setting_weather,
        listOf(WeatherPlace.NONE to R.string.weather_none, WeatherPlace.CITY to R.string.weather_city, WeatherPlace.POSITION to R.string.weather_position).named(),
        config.weather,
    ) { place -> if (place == WeatherPlace.POSITION) askPosition.ask() else viewModel.update { it.copy(weather = place) } }
    if (askPosition.denied) Denied()
    if (config.weather == WeatherPlace.CITY) CityChoice(viewModel, config.city)
    if (config.weather != WeatherPlace.NONE) Text(stringResource(R.string.weather_credit), fontSize = 14.sp, lineHeight = 19.sp)

    Section(R.string.departure) {
        Text(stringResource(R.string.departure_text), fontSize = 14.sp, lineHeight = 19.sp)
        AddressField(R.string.place_home, config.homeAddress) { address -> viewModel.update { it.copy(homeAddress = address) } }
        AddressField(R.string.place_work, config.workAddress) { address -> viewModel.update { it.copy(workAddress = address) } }
    }

    Section(R.string.setting_home) {
        Toggle(stringResource(R.string.show_agenda), config.agenda) { on -> if (on) askAgenda.ask() else viewModel.update { it.copy(agenda = false) } }
        if (askAgenda.denied) Denied()
        if (config.agenda) PillButton(stringResource(R.string.calendars_choose), SettingsButton, Color.White) { viewModel.show(Sheet.Calendars) }
        Toggle(stringResource(R.string.show_messages), config.messages) { on -> viewModel.update { it.copy(messages = on) } }
        Toggle(stringResource(R.string.show_music), config.music) { on -> viewModel.update { it.copy(music = on) } }

        var allowed by remember { mutableStateOf(NotificationService.allowed(context)) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationService.allowed(context) }
        if (!allowed && (config.messages || config.music)) {
            Text(stringResource(R.string.notification_access), fontSize = 15.sp, lineHeight = 21.sp)
            PillButton(stringResource(R.string.notification_access_open), SettingsButton, Color.White) { openNotificationAccess(context) }
        }
    }
}

/** Enregistre au fil de la saisie : rien à valider. */
@Composable
private fun AddressField(name: Int, saved: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var address by remember { mutableStateOf(saved) }
    // Une sauvegarde restaurée remplace le texte affiché.
    LaunchedEffect(saved) { if (saved != address.trim()) address = saved }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.permission_denied), fontSize = 15.sp, lineHeight = 21.sp, color = Accent)
        PillButton(stringResource(R.string.app_info), SettingsButton, Color.White) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
}

private fun openNotificationAccess(context: Context) {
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (city != null) Text("${city.name}, ${city.region}", fontSize = 17.sp)
        InputBox(name, { name = it }, stringResource(R.string.city_search), ImeAction.Search, onAction = ::search)
        if (name.isNotBlank() && found.isEmpty()) PillButton(stringResource(R.string.city_find), SettingsButton, Color.White, onClick = ::search)
        problem?.let { Text(stringResource(it), fontSize = 15.sp, color = Accent) }
        found.forEach { option ->
            PillButton("${option.name}, ${option.region}", SettingsButton, Color.White, Modifier.fillMaxWidth()) {
                viewModel.update { it.copy(city = option) }
                name = ""
                found = emptyList()
            }
        }
    }
}

@Composable
fun Toggle(name: String, on: Boolean, onPanel: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), fontSize = 17.sp)
        Switch(
            on,
            onCheckedChange = null,
            colors = if (onPanel) {
                SwitchDefaults.colors(checkedTrackColor = PanelStrong, checkedThumbColor = Panel, uncheckedTrackColor = PanelButton, uncheckedThumbColor = PanelInk, uncheckedBorderColor = PanelInk)
            } else {
                SwitchDefaults.colors(checkedTrackColor = Panel, checkedThumbColor = PanelStrong)
            },
        )
    }
}
