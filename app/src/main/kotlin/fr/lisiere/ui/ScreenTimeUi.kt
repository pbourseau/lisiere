package fr.lisiere.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.LauncherConfig

private val limits = listOf(15, 30, 45, 60, 90, 120)

@Composable
fun durationOf(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.duration_minutes, minutes) else stringResource(R.string.duration_hours, minutes / 60, minutes % 60)

/** Les applis du jour, de la plus utilisée à la moins utilisée. */
@Composable
fun ScreenTimeSheet(viewModel: LauncherViewModel, catalog: Catalog) {
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshUsage() }
    // Une appli peut avoir plusieurs entrées dans la liste, mais un seul temps.
    val rows = (catalog.apps + catalog.hidden).filter { !it.entry.work }.distinctBy { it.entry.packageName }
        .mapNotNull { app -> usage[app.entry.packageName]?.takeIf { it.minutes > 0 }?.let { app to it } }
        .sortedByDescending { it.second.millis }.take(8)
    Title(stringResource(R.string.screen_time_title, durationOf((usage.values.sumOf { it.millis } / 60_000).toInt())))
    val longest = rows.firstOrNull()?.second?.millis ?: 1
    rows.forEach { (app, used) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(app.name, Modifier.weight(1f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${durationOf(used.minutes)}, ${pluralStringResource(R.plurals.opens, used.opens, used.opens)}", fontSize = 14.sp)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(PanelButton, CircleShape)) {
                Box(Modifier.fillMaxWidth(used.millis.toFloat() / longest).height(6.dp).background(PanelStrong, CircleShape))
            }
        }
    }
}

@Composable
fun LimitSheet(app: ShownApp, viewModel: LauncherViewModel, config: LauncherConfig) {
    Title(stringResource(R.string.limit_title, app.name))
    Text(stringResource(R.string.limit_text), fontSize = 15.sp)
    UsageAccess(viewModel, PanelButton, PanelInk)
    limits.chunked(3).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { minutes ->
                SheetButton(durationOf(minutes), Modifier.weight(1f), strong = config.limits[app.id] == minutes) {
                    viewModel.update { it.limit(app.id, minutes) }
                    viewModel.show(Sheet.AppMenu(app.id))
                }
            }
        }
    }
    SheetButton(stringResource(R.string.limit_none), enabled = app.id in config.limits) {
        viewModel.update { it.limit(app.id, null) }
        viewModel.show(Sheet.AppMenu(app.id))
    }
}

/** Demande l'accès au temps d'écran ; rien s'il est déjà donné. */
@Composable
fun UsageAccess(viewModel: LauncherViewModel, ground: Color, ink: Color) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(viewModel.screenTime.allowed()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = viewModel.screenTime.allowed() }
    if (allowed) return
    Text(stringResource(R.string.usage_access), fontSize = 15.sp, lineHeight = 21.sp)
    PillButton(stringResource(R.string.usage_access_open), ground, ink) { openUsageAccess(context) }
}

private fun openUsageAccess(context: Context) {
    // Certains téléphones n'ont que la liste de toutes les applis, pas la page de Lisière.
    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
}
