package me.pallino.logic

import kotlinx.serialization.json.*
import me.pallino.data.Reminder
import me.pallino.data.Task
import me.pallino.data.sid
import me.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class ReminderContractTest {
    @Test fun sameReminderMinutesAndDeadlinesAsWeb() {
        val text = checkNotNull(javaClass.getResourceAsStream("/reminders.json")).bufferedReader().use { it.readText() }
        val cases = Json.parseToJsonElement(text).jsonObject.getValue("cases").jsonArray
        check(cases.isNotEmpty())
        for (item in cases) {
            val c = item.jsonObject
            fun field(key: String) = c[key]?.jsonPrimitive?.content
            fun date(key: String) = field(key)?.let { LocalDate.parse(it) }
            val name = field("name")!!
            val t = Task(tid(1), sid(0), name, day = date("day"), time = field("time").orEmpty(),
                deadline = date("deadline"), deadlineTime = field("deadlineTime").orEmpty(),
                done = field("done").toBoolean(), who = field("who").orEmpty(),
                reminders = c["at"]?.jsonArray.orEmpty().map { Reminder.At(LocalDateTime.parse(it.jsonPrimitive.content)) } +
                    c["before"]?.jsonArray.orEmpty().map { Reminder.Before(it.jsonPrimitive.int) })
            val actual = alarms(listOf(t), LocalDate.ofEpochDay(0), field("lead")?.toInt())
            assertEquals(name, c.getValue("expected").jsonArray.map { it.jsonPrimitive.content }, actual.map { it.at.toString() })
            field("now")?.let { assertEquals(name, field("passed").toBoolean(), t.deadlinePassed(LocalDateTime.parse(it))) }
        }
    }

    @Test fun fiftyThousandSchedulesAgainstJavaTime() {
        val random = Random(54618)
        repeat(50_000) {
            val day = LocalDate.ofEpochDay(random.nextLong(-60000, 2000000))
            val hour = random.nextInt(24)
            val minute = random.nextInt(60)
            val time = "${(hour + 11) % 12 + 1}:${minute.toString().padStart(2, '0')} " + if (hour < 12) "AM" else "PM"
            val lead = random.nextInt(20000)
            val start = day.atTime(hour, minute)
            val earlier = start.minusMinutes(lead.toLong())
            val t = Task(tid(1), sid(0), "Check", day = day, time = time, deadline = day, deadlineTime = time,
                reminders = listOf(Reminder.At(earlier.plusSeconds(50)), Reminder.Before(lead), Reminder.Before(0)))
            assertEquals(listOf(earlier, start).distinct(), alarms(listOf(t), day, lead).map { it.at })
            val now = start.plusSeconds(random.nextLong(-100, 101))
            assertEquals(now > start, t.deadlinePassed(now))
        }
    }
}
