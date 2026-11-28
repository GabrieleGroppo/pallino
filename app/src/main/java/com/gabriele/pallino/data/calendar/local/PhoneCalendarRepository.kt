package com.gabriele.pallino.data.calendar.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.core.content.ContextCompat
import com.gabriele.pallino.data.calendar.CalendarEvent
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.calendar.CalendarRepository
import com.gabriele.pallino.data.calendar.PhoneCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * [CalendarRepository] on Android's calendar provider, with READ_CALENDAR. A calendar's id is its account's and the
 * one its account syncs it with (Google's, for one of Google), so that it is the same on another phone; one of the
 * phone alone has the provider's number.
 */
class PhoneCalendarRepository(private val context: Context) : CalendarRepository {
    private val resolver = context.contentResolver

    /** Goes up at every [refresh]. */
    private val checks = MutableStateFlow(0)

    /**
     * Once at the start and at every [refresh], then at every change of the calendars or their events. The observer is
     * registered again at each refresh: without access, the provider refuses it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val changes: Flow<Unit> = checks.flatMapLatest { merge(flowOf(Unit), providerChanges()) }.conflate()

    private fun providerChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = granted() && runCatching { resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }.isSuccess
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
    }

    override fun observeAccess(): Flow<Boolean> = checks.map { granted() }.distinctUntilChanged()

    override fun observeCalendars(): Flow<List<PhoneCalendar>> =
        changes.map { rows().map { it.calendar } }.flowOn(Dispatchers.IO).distinctUntilChanged()

    override fun observeEvents(calendars: Set<CalendarId>, from: LocalDate, to: LocalDate): Flow<List<CalendarEvent>> =
        if (calendars.isEmpty()) flowOf(emptyList())
        else changes.map { events(calendars, from, to) }.flowOn(Dispatchers.IO).distinctUntilChanged()

    override fun refresh() = checks.update { it + 1 }

    private fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** A calendar with the provider's number for it, which its events are known by. */
    private class Row(val number: Long, val calendar: PhoneCalendar)

    private fun rows(): List<Row> {
        if (!granted()) return emptyList()
        val columns = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars._SYNC_ID,
            Calendars.CALENDAR_COLOR,
        )
        val rows = runCatching {
            resolver.query(Calendars.CONTENT_URI, columns, null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val number = c.getLong(0)
                        val account = c.getString(2).orEmpty()
                        val type = c.getString(3).orEmpty()
                        val synced = c.getString(4).orEmpty()
                        val id = if (synced.isEmpty()) "$type|$account|#$number" else "$type|$account|$synced"
                        val name = c.getString(1).orEmpty().ifBlank { account }
                        add(Row(number, PhoneCalendar(CalendarId(id), name, account, c.getInt(5))))
                    }
                }
            }
        }.getOrNull().orEmpty()
        return rows.sortedWith(compareBy({ it.calendar.account.lowercase() }, { it.calendar.name.lowercase() }))
    }

    private fun events(calendars: Set<CalendarId>, from: LocalDate, to: LocalDate): List<CalendarEvent> {
        val shown = rows().filter { it.calendar.id in calendars }.associateBy { it.number }
        if (shown.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        // a day more on each side: an all-day event is kept in UTC, which may be a day off the phone's
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val columns = arrayOf(
            Instances._ID, Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
            Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DISPLAY_COLOR, Instances.STATUS, Instances.SELF_ATTENDEE_STATUS,
        )
        // numbers the provider gave: nothing typed by anyone goes in the query
        val selection = "${Instances.CALENDAR_ID} IN (${shown.keys.joinToString(",")})"
        val first = from.atStartOfDay()
        val last = to.plusDays(1).atStartOfDay()
        val events = runCatching {
            resolver.query(uri, columns, selection, null, "${Instances.BEGIN} ASC")?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (c.getInt(9) == Events.STATUS_CANCELED) continue
                        if (c.getInt(10) == Attendees.ATTENDEE_STATUS_DECLINED) continue
                        val calendar = shown[c.getLong(2)] ?: continue
                        val allDay = c.getInt(6) == 1
                        val start = clockOf(c.getLong(4), allDay, zone)
                        val stop = clockOf(c.getLong(5), allDay, zone).coerceAtLeast(start)
                        // within the days asked: a moment on one of them, or something of it in them
                        val inside = if (stop == start) !start.isBefore(first) && start.isBefore(last) else stop.isAfter(first) && start.isBefore(last)
                        if (!inside) continue
                        add(
                            CalendarEvent(
                                id = c.getLong(0).toString(), calendar = calendar.calendar.id, title = c.getString(3).orEmpty(),
                                start = start, end = stop, allDay = allDay, location = c.getString(7).orEmpty(),
                                color = if (c.isNull(8)) calendar.calendar.color else c.getInt(8),
                                link = ContentUris.withAppendedId(Events.CONTENT_URI, c.getLong(1)).toString(),
                            ),
                        )
                    }
                }
            }
        }.getOrNull().orEmpty()
        return events.sortedBy { it.start }
    }

    /** The provider's [millis] on the phone's clock; an all-day event's are midnights in UTC, which are its days. */
    private fun clockOf(millis: Long, allDay: Boolean, zone: ZoneId): LocalDateTime =
        if (allDay) Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay()
        else LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
}
