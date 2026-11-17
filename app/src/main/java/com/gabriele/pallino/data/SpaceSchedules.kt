package com.gabriele.pallino.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import kotlin.math.abs

/** Weekdays refer to the start day when a window runs past midnight. End is exclusive. */
data class SpaceSchedule(
    val id: String = UUID.randomUUID().toString(),
    val space: SpaceId,
    val days: Set<DayOfWeek>,
    val start: LocalTime = LocalTime.of(9, 0),
    val end: LocalTime = LocalTime.of(18, 0),
    val allDay: Boolean = false,
    val enabled: Boolean = true,
) {
    fun matches(now: LocalDateTime): Boolean {
        if (!enabled || days.isEmpty()) return false
        if (allDay) return now.dayOfWeek in days
        val time = now.toLocalTime()
        return when {
            start == end -> false
            start < end -> now.dayOfWeek in days && time >= start && time < end
            else -> (now.dayOfWeek in days && time >= start) || (now.minusDays(1).dayOfWeek in days && time < end)
        }
    }
}

/** Aggregated context counts only: no task text or individual opening log is stored. */
data class SpaceHabit(val space: SpaceId, val day: DayOfWeek, val hour: Int, val count: Int)

data class SpaceOpeningPreferences(
    val enabled: Boolean = false,
    val learnHabits: Boolean = false,
    val rules: List<SpaceSchedule> = emptyList(),
    val habits: List<SpaceHabit> = emptyList(),
) {
    /** Explicit rules win. A low-confidence or sparse classifier abstains and keeps the last space. */
    fun choose(now: LocalDateTime, validSpaces: Set<SpaceId>): SpaceId? {
        if (!enabled) return null
        rules.firstOrNull { it.space in validSpaces && it.matches(now) }?.let { return it.space }
        if (!learnHabits) return null
        val votes = habits.filter {
            val hours = abs(it.hour - now.hour)
            it.space in validSpaces && it.day == now.dayOfWeek && minOf(hours, 24 - hours) <= 1
        }.groupBy { it.space }.mapValues { (_, samples) -> samples.sumOf { it.count.toLong() } }
        val total = votes.values.sum()
        val winner = votes.maxByOrNull { it.value } ?: return null
        return winner.key.takeIf { total >= 4 && winner.value.toDouble() / total >= 0.70 }
    }

    /** Learning is opt-in and bounded to 168 bins per space. Automatic predictions are never fed back in. */
    fun record(space: SpaceId, now: LocalDateTime): SpaceOpeningPreferences {
        if (!enabled || !learnHabits) return this
        val index = habits.indexOfFirst { it.space == space && it.day == now.dayOfWeek && it.hour == now.hour }
        val updated = habits.toMutableList()
        if (index < 0) updated += SpaceHabit(space, now.dayOfWeek, now.hour, 1)
        else updated[index] = updated[index].copy(count = (updated[index].count + 1).coerceAtMost(1000))
        return copy(habits = updated)
    }

    /** Rules and samples of the spaces [spaceOf] keeps (null drops them: a deleted space), moved to what it says. */
    fun remap(spaceOf: (SpaceId) -> SpaceId?): SpaceOpeningPreferences = copy(
        rules = rules.mapNotNull { r -> spaceOf(r.space)?.let { r.copy(space = it) } },
        habits = habits.mapNotNull { h -> spaceOf(h.space)?.let { h.copy(space = it) } },
    )

    fun encode(): String = JSONObject().put("enabled", enabled).put("learnHabits", learnHabits)
        .put("rules", JSONArray(rules.map { r -> JSONObject().put("id", r.id).put("space", r.space.value)
            .put("days", JSONArray(r.days.sortedBy { it.value }.map { it.value })).put("start", r.start.toString())
            .put("end", r.end.toString()).put("allDay", r.allDay).put("enabled", r.enabled) }))
        .put("habits", JSONArray(habits.map { h -> JSONObject().put("space", h.space.value).put("day", h.day.value).put("hour", h.hour).put("count", h.count) }))
        .toString()

    companion object {
        fun read(text: String?): SpaceOpeningPreferences = runCatching {
            val o = JSONObject(text.orEmpty())
            fun objects(key: String): List<JSONObject> = o.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
            val rules = objects("rules").mapNotNull { r -> runCatching {
                val days = r.getJSONArray("days")
                SpaceSchedule(r.getString("id"), SpaceId(r.getString("space")), (0 until days.length()).map { DayOfWeek.of(days.getInt(it)) }.toSet(),
                    LocalTime.parse(r.getString("start")), LocalTime.parse(r.getString("end")), r.optBoolean("allDay"), r.optBoolean("enabled", true))
                    .takeIf { it.days.isNotEmpty() && (it.allDay || it.start != it.end) }
            }.getOrNull() }.distinctBy { it.id }
            val habits = objects("habits").mapNotNull { h -> runCatching {
                SpaceHabit(SpaceId(h.getString("space")), DayOfWeek.of(h.getInt("day")), h.getInt("hour"), h.getInt("count").coerceIn(1, 1000))
                    .takeIf { it.hour in 0..23 }
            }.getOrNull() }.groupBy { Triple(it.space, it.day, it.hour) }.values.map { samples ->
                samples.first().copy(count = samples.sumOf { it.count.toLong() }.coerceAtMost(1000).toInt())
            }
            SpaceOpeningPreferences(o.optBoolean("enabled"), o.optBoolean("learnHabits"), rules, habits)
        }.orNullLogged("reading the space schedules") ?: SpaceOpeningPreferences()
    }
}
