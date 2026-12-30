package fr.lisiere.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import fr.lisiere.config.Folder
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.SessionEnd
import fr.lisiere.config.SessionLimit
import fr.lisiere.info.DayUsage
import fr.lisiere.info.averageOf
import fr.lisiere.system.LockService
import java.time.format.TextStyle

/** Minutes dans une journée : au-delà, une limite n'aurait pas de sens. */
private const val DAY = 24 * 60
private const val LONGEST_PAUSE = 3600

@Composable
fun durationOf(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.duration_minutes, minutes) else stringResource(R.string.duration_hours, minutes / 60, minutes % 60)

/** Sept jours en barres, et les applis du jour choisi. Toucher une appli montre ses sept jours à elle. */
@Composable
fun ScreenTimeSheet(viewModel: LauncherViewModel, catalog: Catalog, locked: Boolean) {
    val week by produceState<List<DayUsage>?>(null) { value = viewModel.screenTime.week() }
    var index by remember { mutableIntStateOf(6) }
    var only by remember { mutableStateOf<ShownApp?>(null) }
    val days = week ?: return Title(stringResource(R.string.setting_screen_time))
    val locale = LocalConfiguration.current.locales[0]
    val day = days[index]
    val filter = only?.entry?.packageName

    @Composable
    fun named(day: DayUsage) = if (day == days.last()) stringResource(R.string.today) else day.day.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) }

    Title(stringResource(R.string.screen_time_day, named(day), durationOf(minutesOf(day.millis(filter)))))
    val average = averageOf(days, filter)?.let { stringResource(R.string.screen_time_average, durationOf(minutesOf(it))) }
    Text(listOfNotNull(only?.name, average).joinToString(", ").ifEmpty { stringResource(R.string.screen_time_no_average) }, Modifier.padding(start = 4.dp), fontSize = 15.sp, color = PanelSoft)
    val highest = days.maxOf { it.millis(filter) }.coerceAtLeast(1)
    SheetCard {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            days.forEachIndexed { i, one ->
                val on = i == index
                val described = stringResource(R.string.screen_time_day, named(one), durationOf(minutesOf(one.millis(filter))))
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.Tab) { index = i }.clearAndSetSemantics {
                        contentDescription = described
                        selected = on
                        onClick {
                            index = i
                            true
                        }
                    }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.height(96.dp), contentAlignment = Alignment.BottomCenter) {
                        val height = (one.millis(filter).toFloat() / highest * 96).coerceAtLeast(2f)
                        Box(Modifier.size(22.dp, height.dp).background(if (on) PanelStrong else PanelBar, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                    }
                    Text(one.day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix("."), fontSize = 13.sp, color = if (on) PanelInk else PanelSoft, fontWeight = if (on) FontWeight.SemiBold else null, maxLines = 1)
                }
            }
        }
    }
    // Une appli peut avoir plusieurs entrées dans la liste, mais un seul temps.
    val rows = (if (locked) catalog.apps else catalog.apps + catalog.hidden).filter { !it.entry.work }.distinctBy { it.entry.packageName }
        .mapNotNull { app -> day.apps[app.entry.packageName]?.takeIf { it.minutes > 0 }?.let { app to it } }
        .sortedByDescending { it.second.millis }.take(8)
    if (rows.isEmpty()) return Hint(stringResource(R.string.screen_time_nothing))
    SheetCard {
        rows.forEach { (app, used) ->
            val on = app.id == only?.id
            SheetRow(app.name, { only = app.takeIf { !on } }, "${durationOf(used.minutes)}, ${pluralStringResource(R.plurals.opens, used.opens, used.opens)}", selected = on, mark = { AppIcon(app, mono = false, viewModel.repository) }) { if (on) Check() }
        }
    }
    Hint(stringResource(R.string.screen_time_hint))
}

private fun minutesOf(millis: Long): Int = (millis / 60_000).toInt()

/** La limite par jour d'une appli. */
@Composable
fun LimitSheet(app: ShownApp, viewModel: LauncherViewModel, config: LauncherConfig) {
    DayLimitSheet(stringResource(R.string.limit_title, app.name), stringResource(R.string.limit_text), config.limits[app.id], viewModel) { minutes -> viewModel.update { it.limit(app.id, minutes) } }
}

@Composable
fun FolderLimitSheet(folder: Folder, viewModel: LauncherViewModel) {
    DayLimitSheet(stringResource(R.string.limit_title, folder.name), stringResource(R.string.folder_limit_text), folder.limit, viewModel) { minutes -> viewModel.update { it.limitFolder(folder.id, minutes) } }
}

@Composable
private fun DayLimitSheet(title: String, text: String, current: Int?, viewModel: LauncherViewModel, onChange: (Int?) -> Unit) {
    Title(title)
    Text(text, fontSize = 15.sp, lineHeight = 21.sp)
    UsageAccess(viewModel)
    ServiceAccess()
    NumberInput(current, R.string.unit_minutes, 1..DAY) { minutes ->
        onChange(minutes)
        viewModel.back()
    }
    SheetButton(stringResource(R.string.limit_none), enabled = current != null) {
        onChange(null)
        viewModel.back()
    }
}

/** Un nombre à taper, prêt à être remplacé ; rien n'est retenu avant le bouton. */
@Composable
fun NumberInput(value: Int?, @StringRes unit: Int, range: IntRange, @StringRes done: Int = R.string.number_done, onDone: (Int) -> Unit) {
    var text by remember { mutableStateOf(value?.toString().orEmpty()) }
    val number = text.toIntOrNull()?.takeIf { it in range }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        InputBox(
            text,
            { typed -> text = typed.filter(Char::isDigit).take(4) },
            "",
            ImeAction.Done,
            Modifier.weight(1f).focusRequester(focus),
            selectAll = true,
            keyboard = KeyboardType.Number,
        ) { number?.let(onDone) }
        Text(stringResource(unit), fontSize = 16.sp)
    }
    if (text.isNotEmpty() && number == null) Hint(stringResource(R.string.number_range, range.first, range.last), PanelAlert)
    SheetButton(stringResource(done), strong = number != null, enabled = number != null) { number?.let(onDone) }
}

/** Le temps à attendre avant de pouvoir confirmer, le même pour toutes les applis. */
@Composable
fun PauseSecondsSheet(viewModel: LauncherViewModel, config: LauncherConfig) {
    Title(stringResource(R.string.pause_seconds))
    NumberInput(config.pauseSeconds, R.string.unit_seconds, 0..LONGEST_PAUSE) { seconds ->
        viewModel.update { it.copy(pauseSeconds = seconds) }
        viewModel.closeSheet()
    }
}

/** Le temps accordé à chaque ouverture, et ce qui se passe au bout. */
@Composable
fun SessionSheet(app: ShownApp, viewModel: LauncherViewModel, config: LauncherConfig) {
    val limit = config.sessions[app.id]
    var end by remember { mutableStateOf(limit?.end ?: SessionEnd.ASK) }
    Title(stringResource(R.string.session_title, app.name))
    Text(stringResource(R.string.session_text), fontSize = 15.sp, lineHeight = 21.sp)
    ServiceAccess()
    SheetCard {
        Choice(R.string.session_end, listOf(SessionEnd.ASK to R.string.session_ask, SessionEnd.CLOSE to R.string.session_close).named(), end) { chosen ->
            end = chosen
            if (limit != null) viewModel.update { it.session(app.id, limit.copy(end = chosen)) }
        }
    }
    NumberInput(limit?.minutes, R.string.unit_minutes, 1..DAY) { minutes ->
        viewModel.update { it.session(app.id, SessionLimit(minutes, end)) }
        viewModel.show(Sheet.AppMenu(app.id))
    }
    SheetButton(stringResource(R.string.limit_none), enabled = limit != null) {
        viewModel.update { it.session(app.id, null) }
        viewModel.show(Sheet.AppMenu(app.id))
    }
}

/** Demande d'activer le service qui sait quelle appli est à l'écran ; rien s'il l'est déjà. */
@Composable
fun ServiceAccess(color: Color = PanelAlert) {
    val context = LocalContext.current
    val active by LockService.active.collectAsStateWithLifecycle()
    if (active) return
    Hint(stringResource(R.string.service_access), color)
    SheetButton(stringResource(R.string.service_access_open)) { openAccessibility(context) }
}

/** Demande l'accès au temps d'écran ; rien s'il est déjà donné. */
@Composable
fun UsageAccess(viewModel: LauncherViewModel, color: Color = PanelAlert) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(viewModel.screenTime.allowed()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = viewModel.screenTime.allowed() }
    if (allowed) return
    Hint(stringResource(R.string.usage_access), color)
    SheetButton(stringResource(R.string.usage_access_open)) { openUsageAccess(context) }
}

private fun openUsageAccess(context: Context) {
    // Certains téléphones n'ont que la liste de toutes les applis, pas la page de Lisière.
    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
}
