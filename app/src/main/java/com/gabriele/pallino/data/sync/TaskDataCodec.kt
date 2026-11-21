package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.HabitProgress
import com.gabriele.pallino.data.MAX_DURATION_MINUTES
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.decodeReminder
import com.gabriele.pallino.data.encode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Duration
import java.time.LocalDate

/**
 * A task as `data` (pallino-cloud's DATA.md, schema 1), which the account keeps without reading it: everything of a
 * task but where it is (space, project, note and parent travel apart). The names are the backup's
 * (`Backup.taskJson`), with ISO-8601 dates for the days. Written over what was last received, so that the fields a
 * newer app wrote go back as they came; read tolerantly: what is missing or unknown is its default, never a refused
 * task. `who` is as it travels (a membership, a name, or empty): the store translates it.
 */
object TaskDataCodec {
    /** [task]'s data over [raw], the `data` last received (null: none), with [who] as it travels. */
    fun write(task: Task, who: String, raw: JsonObject?): JsonObject = JsonObject(
        (raw ?: JsonObject(emptyMap())) + mapOf(
            "schema" to JsonPrimitive(1),
            "title" to JsonPrimitive(task.title),
            "desc" to JsonPrimitive(task.desc),
            "due" to date(task.day),
            "time" to JsonPrimitive(task.time),
            "deadline" to date(task.deadline),
            "deadlineTime" to JsonPrimitive(task.deadlineTime),
            "prio" to JsonPrimitive(task.prio),
            "durationMinutes" to (task.duration?.let { JsonPrimitive(it.toMinutes()) } ?: JsonNull),
            "tags" to JsonArray(task.tags.map(::JsonPrimitive)),
            "who" to JsonPrimitive(who),
            "location" to JsonPrimitive(task.location),
            "done" to JsonPrimitive(task.done),
            "started" to JsonPrimitive(task.started),
            "reminders" to JsonArray(task.reminders.map { JsonPrimitive(it.encode()) }),
            "recurrence" to (task.recurrence?.let(::recurrence) ?: JsonNull),
            "habit" to habit(task.habit),
            "source" to JsonPrimitive(task.source),
        ),
    )

    /**
     * The task [data] describes, in the envelope of [envelope] (its id, space and links, which travel apart); `who` as
     * it came.
     */
    fun read(data: JsonObject, envelope: Task): Task = envelope.copy(
        title = data.text("title"),
        desc = data.text("desc"),
        day = data.day("due"),
        time = data.text("time"),
        deadline = data.day("deadline"),
        deadlineTime = data.text("deadlineTime"),
        prio = data.primitive("prio")?.intOrNull?.takeIf { it in 1..4 } ?: 4,
        // from a minute to a day, as the app writes them; anything else is no duration
        duration = data.primitive("durationMinutes")?.longOrNull?.takeIf { it in 1..MAX_DURATION_MINUTES }?.let(Duration::ofMinutes),
        tags = data.strings("tags"),
        who = data.text("who"),
        location = data.text("location"),
        done = data.primitive("done")?.booleanOrNull ?: false,
        started = data.primitive("started")?.booleanOrNull ?: false,
        reminders = data.strings("reminders").mapNotNull(::decodeReminder),
        recurrence = (data["recurrence"] as? JsonObject)?.let(::readRecurrence),
        habit = (data["habit"] as? JsonObject)?.let(::readHabit) ?: HabitProgress(),
        source = data.text("source"),
    )

    /** `who` as `data` has it, or empty. */
    fun who(data: JsonObject): String = data.text("who")

    private fun date(day: LocalDate?): JsonElement = day?.let { JsonPrimitive(it.toString()) } ?: JsonNull

    private fun recurrence(r: Recurrence) = JsonObject(
        mapOf(
            "unit" to JsonPrimitive(r.unit.name), "interval" to JsonPrimitive(r.interval),
            "fromCompletion" to JsonPrimitive(r.fromCompletion), "anchorDay" to (r.anchorDay?.let { JsonPrimitive(it) } ?: JsonNull),
        ),
    )

    private fun habit(h: HabitProgress) = JsonObject(
        mapOf(
            "total" to JsonPrimitive(h.total), "streak" to JsonPrimitive(h.streak), "best" to JsonPrimitive(h.best),
            "lastCompleted" to date(h.lastCompleted), "lastScheduled" to date(h.lastScheduled),
        ),
    )

    private fun readRecurrence(o: JsonObject): Recurrence? = runCatching {
        Recurrence(
            RepeatUnit.valueOf(o.text("unit")), o.primitive("interval")?.intOrNull ?: 1, o.primitive("fromCompletion")?.booleanOrNull ?: false,
            o.primitive("anchorDay")?.intOrNull,
        )
    }.getOrNull()

    private fun readHabit(o: JsonObject) = HabitProgress(
        (o.primitive("total")?.intOrNull ?: 0).coerceAtLeast(0), (o.primitive("streak")?.intOrNull ?: 0).coerceAtLeast(0),
        (o.primitive("best")?.intOrNull ?: 0).coerceAtLeast(0), o.day("lastCompleted"), o.day("lastScheduled"),
    )

    private fun JsonObject.primitive(key: String) = this[key] as? JsonPrimitive
    private fun JsonObject.text(key: String) = primitive(key)?.takeIf { it.isString }?.contentOrNull.orEmpty()
    private fun JsonObject.day(key: String) = primitive(key)?.contentOrNull?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun JsonObject.strings(key: String) = (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }.orEmpty()
}
