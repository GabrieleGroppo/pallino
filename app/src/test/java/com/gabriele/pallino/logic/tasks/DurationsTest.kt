package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.reminderTokenAtCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class DurationsTest {
    private fun minutes(text: String) = findDuration(text)?.first?.toMinutes()
    private val now = LocalDate.of(2026, 11, 2).atTime(9, 0)

    @Test fun writtenAfterATildeInEnglishOrItalian() {
        assertEquals(15L, minutes("~15m"))
        assertEquals(30L, minutes("~30min"))
        assertEquals(45L, minutes("~45 min"))
        assertEquals(20L, minutes("~20 minuti"))
        assertEquals(60L, minutes("~1h"))
        assertEquals(90L, minutes("~1h30"))
        assertEquals(90L, minutes("~1h30m"))
        assertEquals(90L, minutes("~1h 30m"))
        assertEquals(90L, minutes("~1.5h"))
        assertEquals(90L, minutes("~1,5h"))
        assertEquals(120L, minutes("~2 ore"))
        assertEquals(60L, minutes("~1 ora"))
        assertEquals(150L, minutes("~2 hours 30 minutes"))
        assertEquals(1440L, minutes("~24h"))
    }

    @Test fun onlyAWholeDurationOfAMinuteToADay() {
        listOf("~30", "~0m", "~25h", "~1441m", "a~1h", "~1h75", "~1.5h30", "~15mila", "~", "1h", "~ 1h").forEach {
            assertNull(it, minutes(it))
        }
        // "1h 3 apples": the 3 has no unit, so it isn't minutes
        assertEquals(60L, minutes("~1h 3 apples"))
    }

    @Test fun typedOnItsOwnAndWrittenBack() {
        assertEquals(Duration.ofMinutes(90), parseDuration("1h30"))
        assertEquals(Duration.ofMinutes(45), parseDuration(" 45m "))
        assertNull(parseDuration("45"))
        assertEquals(Duration.ofMinutes(45), parseDuration("45", bareMinutes = true))
        assertNull(parseDuration("0", bareMinutes = true))
        assertEquals(listOf("15m", "1h", "1h30", "24h"), listOf(15L, 60L, 90L, 1440L).map { durationToken(Duration.ofMinutes(it)) })
        assertEquals(listOf("15 min", "1 h", "1 h 30 min"), listOf(15L, 60L, 90L).map { durationLabel(Duration.ofMinutes(it)) })
    }

    @Test fun theBarOffersTheUsualOnesAfterATilde() {
        assertEquals("", durationTokenAtCursor("Read ~", 6))
        assertEquals("1", durationTokenAtCursor("Read ~1", 7))
        assertNull(durationTokenAtCursor("Read a~1", 8))
        assertNull(durationTokenAtCursor("Read ~1h now", 12))
        assertEquals(listOf(15L, 30L, 60L, 120L), durationSuggestions("").map { it.toMinutes() })
        assertEquals(listOf(15L), durationSuggestions("1").map { it.toMinutes() }.filter { it < 60 })
        assertEquals(listOf(60L), durationSuggestions("1h").map { it.toMinutes() })
        assertTrue(durationSuggestions("9").isEmpty())
    }

    @Test fun theTaskFieldTakesItOutOfTheTitleAndKeepsTheRest() {
        val p = TaskParse("Ripassare capitolo 3 domani alle 15 ~1h30 #esame", now = now)
        val t = p.toTask(sid(0))
        assertEquals("Ripassare capitolo 3", t.title)
        assertEquals(Duration.ofMinutes(90), t.duration)
        assertEquals("3:00 PM", t.time)
        assertEquals(now.toLocalDate().plusDays(1), t.day)
        assertEquals(listOf("esame"), t.tags)
        assertTrue("1 h 30 min" in p.chips)
        // "~2 ore" is how long, not when; ";30m" stays a reminder, "~30" stays in the title
        val q = TaskParse("Studiare ~2 ore ;30m", now = now)
        assertEquals(Duration.ofMinutes(120), q.duration)
        assertEquals(null, q.time)
        assertEquals(1, q.reminders.size)
        assertEquals("Studiare", q.toTask(sid(0)).title)
        assertEquals("Leggere ~30 pagine", TaskParse("Leggere ~30 pagine", now = now).toTask(sid(0)).title)
        assertNull(TaskParse("Leggere ~30 pagine", now = now).duration)
        assertEquals(";30m", ";" + reminderTokenAtCursor("Studiare ;30m", 13))
    }

    @Test fun theDurationCanBeReplaced() {
        assertEquals("Read chapter 3 ~45m", TaskParse("Read ~1h chapter 3", now = now).withDuration(Duration.ofMinutes(45)))
        assertEquals("Read chapter 3", TaskParse("Read ~1h chapter 3", now = now).withDuration(null))
        assertEquals("Read ~2h", TaskParse("Read", now = now).withDuration(Duration.ofHours(2)))
    }
}
