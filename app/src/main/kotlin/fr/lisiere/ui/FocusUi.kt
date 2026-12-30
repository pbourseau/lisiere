package fr.lisiere.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.config.LauncherConfig
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.util.Date

@Composable
fun clockTime(millis: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(millis))

/** Lance une séance de concentration, ou arrête celle en cours après la même attente qu'une confirmation. */
@Composable
fun FocusSheet(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Title(stringResource(R.string.focus))
    if (config.focusUntil > System.currentTimeMillis()) {
        var left by remember { mutableIntStateOf(config.pauseSeconds) }
        LaunchedEffect(Unit) {
            while (left > 0) {
                delay(1_000)
                left--
            }
        }
        Text(stringResource(R.string.focus_until, clockTime(config.focusUntil)), fontSize = 15.sp)
        SheetButton(stringResource(R.string.focus_continue), strong = true) { viewModel.closeSheet() }
        SheetButton(if (left > 0) stringResource(R.string.focus_stop_wait, left) else stringResource(R.string.focus_stop), enabled = left == 0) { viewModel.stopFocus() }
        return
    }
    val context = LocalContext.current
    val dark = darkPanels(config)
    Text(stringResource(R.string.focus_text), fontSize = 15.sp, lineHeight = 21.sp)
    SheetCard {
        SheetRow(stringResource(R.string.focus_apps), { viewModel.show(Sheet.FocusApps) }, config.focusApps.mapNotNull(catalog::app).joinToString { it.name }.ifEmpty { stringResource(R.string.focus_apps_none) }) { Chevron() }
    }
    NumberInput(config.focusMinutes, R.string.unit_minutes, 1..24 * 60, R.string.focus_start) { viewModel.startFocus(it) }
    SheetButton(stringResource(R.string.focus_until_time)) {
        val now = LocalTime.now()
        val dialog = if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        TimePickerDialog(
            context,
            dialog,
            { _, hour, minute ->
                val wait = hour * 60 + minute - LocalTime.now().let { it.hour * 60 + it.minute }
                // Une heure déjà passée est celle de demain.
                viewModel.startFocus(if (wait > 0) wait else wait + 24 * 60)
            },
            (now.hour + 1) % 24,
            0,
            DateFormat.is24HourFormat(context),
        ).show()
    }
}

@Composable
fun FocusAppsSheet(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Title(stringResource(R.string.focus_apps))
    SheetCard {
        catalog.apps.forEach { app ->
            val on = app.id in config.focusApps
            SheetRow(nameOf(app), {
                viewModel.update { it.copy(focusApps = if (on) it.focusApps - app.id else it.focusApps + app.id) }
            }, selected = on, mark = { AppIcon(app, mono = false, viewModel.repository) }) { if (on) Check() }
        }
    }
    SheetButton(stringResource(R.string.number_done), strong = true) { viewModel.back() }
}

/** Sous l'horloge, tant que la séance dure. */
@Composable
fun FocusLine(viewModel: LauncherViewModel, config: LauncherConfig) {
    Text(
        stringResource(R.string.focus_until, clockTime(config.focusUntil)),
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { viewModel.show(Sheet.Focus) }.heightIn(min = 40.dp).wrapContentHeight(),
        color = Accent,
        fontSize = 16.sp,
        style = onWallpaper(),
    )
}
