package com.gabriele.pallino.logic.focus

import com.gabriele.pallino.data.PERSONAL
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MoodTest {
    private val day = LocalDate.of(2026, 11, 25)
    private val now = day.atTime(12, 0)
    private fun task(n: Int, title: String = "Task $n", day: LocalDate? = null, deadline: LocalDate? = null, deadlineTime: String = "") =
        Task(tid(n), PERSONAL, title, day = day, deadline = deadline, deadlineTime = deadlineTime)

    @Test fun nothingPressingIsCalm() {
        val m = pallinoMood(listOf(task(1, day = day), task(2, day = day.plusDays(1)), task(3, deadline = day.plusDays(3))), now)
        assertEquals(Mood.Calm, m.mood)
        assertEquals(3, m.open)
        assertEquals(0, m.overdue)
    }

    @Test fun nothingLeftIsHappyEvenWithoutATaskJustDone() {
        val m = pallinoMood(emptyList(), now)
        assertEquals(Mood.Happy, m.mood)
        assertFalse(m.justDone)
    }

    @Test fun aDeadlineCloseWorriesAndTheNearestIsTheOneToSay() {
        val m = pallinoMood(
            listOf(task(1, deadline = day.plusDays(2)), task(2, "Thesis", deadline = day.plusDays(1), deadlineTime = "9:00 AM"), task(3, deadline = day.plusDays(1), deadlineTime = "5:00 PM")),
            now,
        )
        assertEquals(Mood.Worried, m.mood)
        assertEquals(3, m.close)
        assertEquals("Thesis", m.nearest?.title)
    }

    @Test fun aDeadlineThreeDaysAwayDoesNotWorryYet() {
        assertEquals(Mood.Calm, pallinoMood(listOf(task(1, deadline = day.plusDays(CLOSE_DAYS + 1))), now).mood)
    }

    @Test fun aFewOverdueWorryAndMoreMakeSad() {
        val two = listOf(task(1, day = day.minusDays(1)), task(2, deadline = day, deadlineTime = "9:00 AM"))
        assertEquals(Mood.Worried, pallinoMood(two, now).mood)
        assertEquals(2, pallinoMood(two, now).overdue)
        // a deadline gone by this morning is overdue, not close
        assertEquals(0, pallinoMood(two, now).close)
        val three = two + task(3, deadline = day.minusDays(4))
        assertEquals(Mood.Sad, pallinoMood(three, now).mood)
        assertEquals(SAD_FROM, pallinoMood(three, now).overdue)
    }

    @Test fun aTaskJustDoneMakesHappyForAWhileWhateverIsWaiting() {
        val late = (1..5).map { task(it, day = day.minusDays(2)) }
        assertEquals(Mood.Happy, pallinoMood(late, now, lastDone = now.minusMinutes(3)).mood)
        assertTrue(pallinoMood(late, now, lastDone = now.minusMinutes(3)).justDone)
        // the minute shown can be behind the tick
        assertEquals(Mood.Happy, pallinoMood(late, now, lastDone = now.plusSeconds(40)).mood)
        assertEquals(Mood.Sad, pallinoMood(late, now, lastDone = now.minus(HAPPY_FOR)).mood)
    }

    @Test fun doneTasksCountForNothing() {
        val m = pallinoMood(listOf(task(1, day = day.minusDays(1)).copy(done = true)), now)
        assertEquals(Mood.Happy, m.mood)
        assertEquals(0, m.open)
    }
}
