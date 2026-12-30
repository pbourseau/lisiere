package fr.lisiere.ui

import android.app.AlarmManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.QuickApp
import fr.lisiere.info.Event
import fr.lisiere.info.Sky
import fr.lisiere.info.Weather
import fr.lisiere.info.WeatherSource
import fr.lisiere.info.nextEvents
import fr.lisiere.system.NotificationService
import fr.lisiere.system.Track
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

/** Un lecteur en pause depuis plus longtemps n'intéresse plus. */
private const val PAUSE_SHOWN = 10 * 60_000L

/** L'heure, la météo, les prochains rendez-vous et la musique. */
@Composable
fun HomeInfo(viewModel: LauncherViewModel, config: LauncherConfig) {
    val now = minuteTime()
    val weather by viewModel.weather.weather.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle, config.weather, config.city, now) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.refreshWeather() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            val usable = WeatherSource.usable(weather, config, now)
            Clock(viewModel, now, usable)
            if (config.forecast && usable != null) Forecast(viewModel, usable, now)
            if (config.focusUntil > now) FocusLine(viewModel, config)
            if (config.alarm) NextAlarm(viewModel, now)
            if (config.screenTime) ScreenTimeLine(viewModel, now)
        }
        if (config.agenda) {
            val source = remember(config.calendars) { viewModel.agenda.events(config.calendars) }
            val events by source.collectAsStateWithLifecycle(emptyList())
            val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
            nextEvents(events, local).forEach { EventCard(it, local) }
        }
        if (config.showNotes) NoteLines(viewModel, config)
        if (config.music) {
            val track by NotificationService.track.collectAsStateWithLifecycle()
            track?.takeIf { it.playing || SystemClock.elapsedRealtime() - it.since < PAUSE_SHOWN }?.let { MusicCard(it) { viewModel.openPlayer(it.packageName) } }
        }
    }
}

/** L'heure actuelle, mise à jour à chaque minute tant que l'écran est visible. */
@Composable
private fun minuteTime(): Long {
    val lifecycle = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(60_000 - now % 60_000)
            }
        }
    }
    return now
}

@Composable
private fun Clock(viewModel: LauncherViewModel, now: Long, weather: Weather?) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(now / 60_000, locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(now).replaceFirstChar { it.titlecase(locale) }
    }
    val shadow = onWallpaper()
    // Sans AM ni PM : la grande horloge n'en a pas la place.
    val time = DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", now).toString()
    Column {
        Text(time, Modifier.opens(QuickApp.CLOCK, viewModel).homeActions(viewModel), color = Color.White, fontSize = 72.sp, lineHeight = 76.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Light, maxLines = 1, style = shadow)
        FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
            Text(if (weather == null) date else "$date, ", Modifier.opens(QuickApp.CALENDAR, viewModel).padding(vertical = 10.dp), fontSize = 16.sp, lineHeight = 21.sp, style = shadow)
            if (weather != null) {
                Text(stringResource(R.string.weather_line, weather.degrees, nameOf(weather)), Modifier.opens(QuickApp.WEATHER, viewModel).padding(vertical = 10.dp), fontSize = 16.sp, lineHeight = 21.sp, style = shadow)
            }
        }
    }
}

/** Les gestes de l'accueil, dans le menu d'actions de TalkBack : sans voir l'écran, on ne sait pas où balayer. */
@Composable
private fun Modifier.homeActions(viewModel: LauncherViewModel): Modifier {
    fun action(name: String, run: () -> Unit) = CustomAccessibilityAction(name) {
        run()
        true
    }
    val actions = listOf(
        action(stringResource(R.string.search)) { viewModel.show(Page.Search) },
        action(stringResource(R.string.settings)) { viewModel.show(Page.Settings) },
        action(stringResource(R.string.action_notifications)) { viewModel.openNotifications() },
    )
    return semantics { customActions = actions }
}

/** Les températures du jour, et la pluie si elle arrive. */
@Composable
private fun Forecast(viewModel: LauncherViewModel, weather: Weather, now: Long) {
    val context = LocalContext.current
    val day = if (weather.low != null && weather.high != null) stringResource(R.string.forecast_day, weather.low, weather.high) else null
    val rain = weather.rainSoon(now)?.let {
        if (it <= now) stringResource(R.string.forecast_rain_now) else stringResource(R.string.forecast_rain, DateFormat.getTimeFormat(context).format(Date(it)))
    }
    val line = listOfNotNull(day, rain).joinToString(", ").ifEmpty { return }
    Text(line.replaceFirstChar { it.uppercase() }, Modifier.opens(QuickApp.WEATHER, viewModel).padding(end = 12.dp, bottom = 10.dp), fontSize = 15.sp, lineHeight = 20.sp, style = onWallpaper())
}

/** Le prochain réveil, s'il sonne dans les vingt-quatre heures. */
@Composable
private fun NextAlarm(viewModel: LauncherViewModel, now: Long) {
    val context = LocalContext.current
    val time = remember(now) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime } ?: return
    if (time - now !in 0..24 * 3_600_000L) return
    Text(stringResource(R.string.next_alarm, DateFormat.getTimeFormat(context).format(Date(time))), Modifier.opens(QuickApp.CLOCK, viewModel).padding(end = 12.dp, bottom = 10.dp), fontSize = 15.sp, lineHeight = 20.sp, style = onWallpaper())
}

/** Un toucher ouvre l'appli, un appui long permet d'en choisir une autre. */
private fun Modifier.opens(use: QuickApp, viewModel: LauncherViewModel): Modifier =
    clip(RoundedCornerShape(5.dp)).combinedClickable(onClick = { viewModel.open(use) }, onLongClick = { viewModel.show(Sheet.QuickChoice(use, goal = null)) })

/** Propose où aller, ou ouvre l'appli de navigation. */
@Composable
fun DepartureButton(viewModel: LauncherViewModel, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(
            role = Role.Button,
            onClick = viewModel::depart,
            onLongClick = { viewModel.show(Sheet.QuickChoice(QuickApp.NAVIGATION, goal = null)) },
        ).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Canvas(Modifier.size(46.dp).background(Color(0x33FFFFFF), CircleShape)) {
            // La flèche de navigation, pointée vers le haut à droite.
            fun at(x: Float, y: Float) = Offset(center.x + x.dp.toPx(), center.y + y.dp.toPx())
            val arrow = Path().apply {
                listOf(at(9f, -9f), at(-9.5f, -1.5f), at(-2f, 2f), at(1.5f, 9.5f)).forEachIndexed { i, point -> if (i == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
                close()
            }
            drawPath(arrow, Color.White)
        }
        Text(stringResource(R.string.departure), fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, style = onWallpaper())
    }
}

@Composable
private fun ScreenTimeLine(viewModel: LauncherViewModel, now: Long) {
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    LaunchedEffect(now) { viewModel.refreshUsage() }
    if (usage.isEmpty()) return
    val total = durationOf((usage.values.sumOf { it.millis } / 60_000).toInt())
    Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { viewModel.show(Sheet.ScreenTime) }.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
        Text(stringResource(R.string.screen_time_line, total), fontSize = 16.sp, style = onWallpaper())
    }
}

@Composable
private fun nameOf(weather: Weather): String = stringResource(
    when (weather.sky) {
        Sky.CLEAR -> if (weather.day) R.string.sky_clear else R.string.sky_clear_night
        Sky.CLOUDS -> R.string.sky_clouds
        Sky.OVERCAST -> R.string.sky_overcast
        Sky.FOG -> R.string.sky_fog
        Sky.DRIZZLE -> R.string.sky_drizzle
        Sky.RAIN -> R.string.sky_rain
        Sky.SHOWERS -> R.string.sky_showers
        Sky.SNOW -> R.string.sky_snow
        Sky.STORM -> R.string.sky_storm
    },
)

@Composable
private fun EventCard(event: Event, now: LocalDateTime) {
    val context = LocalContext.current
    val tomorrow = event.begin.toLocalDate() > now.toLocalDate()
    val hours = when {
        event.allDay && tomorrow -> stringResource(R.string.event_all_day_tomorrow)
        event.allDay -> stringResource(R.string.event_all_day)
        else -> stringResource(R.string.event_times, hour(context, event.begin), hour(context, event.end)).let { if (tomorrow) stringResource(R.string.event_tomorrow, it) else it }
    }
    InfoCard(event.title.ifBlank { stringResource(R.string.event_untitled) }, hours, { open(context, event) }) {
        Box(Modifier.size(4.dp, 36.dp).background(Color(event.color).copy(alpha = 1f), CircleShape))
    }
}

fun hour(context: Context, time: LocalDateTime): String = DateFormat.getTimeFormat(context).format(Date.from(time.atZone(ZoneId.systemDefault()).toInstant()))

private fun open(context: Context, event: Event) {
    val zone = if (event.allDay) ZoneId.of("UTC") else ZoneId.systemDefault()
    val intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin.atZone(zone).toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.atZone(zone).toInstant().toEpochMilli())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Rien à faire si aucune appli d'agenda n'est installée.
    runCatching { context.startActivity(intent) }
}

@Composable
private fun MusicCard(track: Track, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { InfoCard(track.title, track.artist, onOpen) }
        RoundButton(stringResource(if (track.playing) R.string.pause else R.string.play), NotificationService::playPause) { if (track.playing) drawPause() else drawPlay(center.x - 5.dp.toPx()) }
        RoundButton(stringResource(R.string.next), NotificationService::next) {
            drawPlay(center.x - 7.dp.toPx())
            drawRect(Color.White, Offset(center.x + 5.dp.toPx(), center.y - 7.dp.toPx()), Size(2.5.dp.toPx(), 14.dp.toPx()))
        }
    }
}

private fun DrawScope.drawPause() {
    val bar = Size(3.5.dp.toPx(), 14.dp.toPx())
    val top = center.y - bar.height / 2
    drawRect(Color.White, Offset(center.x - 6.dp.toPx(), top), bar)
    drawRect(Color.White, Offset(center.x + 2.5.dp.toPx(), top), bar)
}

private fun DrawScope.drawPlay(left: Float) {
    val half = 7.dp.toPx()
    val triangle = Path().apply {
        moveTo(left, center.y - half)
        lineTo(left + 12.dp.toPx(), center.y)
        lineTo(left, center.y + half)
        close()
    }
    drawPath(triangle, Color.White)
}

@Composable
fun RoundButton(description: String, onClick: () -> Unit, draw: DrawScope.() -> Unit) {
    Canvas(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Color(0x33FFFFFF))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        onDraw = draw,
    )
}

@Composable
private fun InfoCard(title: String, detail: String, onClick: () -> Unit, mark: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 46.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        mark()
        Column {
            val shadow = onWallpaper()
            Text(title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shadow)
            if (detail.isNotBlank()) Text(detail, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shadow)
        }
    }
}
