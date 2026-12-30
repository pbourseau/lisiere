package fr.lisiere.info

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Un rendez-vous, aux heures du téléphone. Pour une journée entière, [end] est le lendemain à minuit. */
data class Event(val id: Long, val title: String, val begin: LocalDateTime, val end: LocalDateTime, val allDay: Boolean, val color: Int, val location: String = "")

/** Un calendrier du téléphone. [visible] est l'avis d'Android, que les applis d'agenda ne tiennent pas toutes à jour. */
data class CalendarInfo(val id: Long, val name: String, val visible: Boolean)

/**
 * Les deux rendez-vous à montrer : ceux d'aujourd'hui qui ne sont pas finis, puis les journées entières,
 * puis ceux de demain.
 */
fun nextEvents(events: List<Event>, now: LocalDateTime): List<Event> {
    val tomorrow = now.toLocalDate().plusDays(1)
    fun rank(event: Event) = when {
        event.begin.toLocalDate() >= tomorrow -> 2
        event.allDay -> 1
        else -> 0
    }
    return events
        .filter { it.end > now && it.begin.toLocalDate() <= tomorrow }
        .sortedWith(compareBy(::rank, { it.begin }))
        .take(2)
}

/** Les rendez-vous d'aujourd'hui et de demain, relus à chaque changement de l'agenda du téléphone. */
class AgendaSource(private val context: Context) {
    /** Ceux de [calendars], ou des calendriers visibles si c'est `null`. */
    fun events(calendars: Set<Long>?): Flow<List<Event>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        if (allowed()) context.contentResolver.registerContentObserver(Instances.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate().map { runCatching { read(calendars) }.getOrDefault(emptyList()) }.flowOn(Dispatchers.IO)

    /** Les calendriers tenus à jour sur ce téléphone, par ordre alphabétique. */
    suspend fun calendars(): List<CalendarInfo> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyList()
        val columns = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.VISIBLE)
        context.contentResolver.query(Calendars.CONTENT_URI, columns, "${Calendars.SYNC_EVENTS} = 1 OR ${Calendars.VISIBLE} = 1", null, null)?.use { row ->
            buildList { while (row.moveToNext()) add(CalendarInfo(row.getLong(0), row.getString(1).orEmpty().trim(), row.getInt(2) == 1)) }
        }.orEmpty().sortedBy { it.name.lowercase() }
    }

    private fun allowed() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private fun read(calendars: Set<Long>?): List<Event> {
        if (!allowed()) return emptyList()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Une journée entière est notée en UTC : on lit une journée de plus de chaque côté.
        val from = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val columns = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.DISPLAY_COLOR, Instances.EVENT_LOCATION)
        val chosen = if (calendars == null) "${Instances.VISIBLE} = 1" else "${Instances.CALENDAR_ID} IN (${calendars.joinToString()})"
        val selection = "$chosen AND ${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED}"
        return context.contentResolver.query(uri, columns, selection, null, null)?.use { row ->
            buildList {
                while (row.moveToNext()) {
                    val allDay = row.getInt(4) == 1
                    fun time(column: Int) = LocalDateTime.ofInstant(Instant.ofEpochMilli(row.getLong(column)), if (allDay) ZoneOffset.UTC else zone)
                    add(Event(row.getLong(0), row.getString(1).orEmpty(), time(2), time(3), allDay, row.getInt(5), row.getString(6).orEmpty()))
                }
            }
        }.orEmpty()
    }
}
