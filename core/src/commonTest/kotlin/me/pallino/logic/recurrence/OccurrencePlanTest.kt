package me.pallino.logic.recurrence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OccurrencePlanTest {
    // Epoch day zero is Thursday, January 1st. No month arithmetic is needed by these rules.
    private val calendar = RecurrenceCalendar({ error("month") }, { 1 }, { _, _ -> error("month") })

    @Test fun weekdaysIgnoreWeekendsAcrossTheEpoch() {
        val rule = Recurrence(RepeatUnit.Weekday)
        assertEquals(-3, rule.next(-6, -6, calendar))
        assertEquals(4, rule.next(1, 3, calendar))
        assertEquals(4, rule.first(2))
    }

    @Test fun overdueAndConsecutiveAreIndependentOfTheRecord() {
        val rule = Recurrence()
        val h = HabitProgress(7, 3, 5, -1, -1)
        assertEquals(0, visibleStreak(3, 0, false, 1))
        assertEquals(3, visibleStreak(3, 0, true, 1))
        assertEquals(HabitProgress(8, 4, 5, 0, 0), rule.complete(0, 0, h, calendar).habit)
        assertEquals(HabitProgress(8, 1, 5, 2, 0), rule.complete(0, 2, h, calendar).habit)
    }

    @Test fun onlyPlainChildrenMoveAndAnUndatedChildStaysUndated() {
        val plan = Recurrence(RepeatUnit.Week).complete(0, 8, HabitProgress(), calendar)
        val moves = mutableListOf<Int?>()
        plan.resetChild(-1, false) { moves.add(it) }
        plan.resetChild(null, false) { moves.add(it) }
        plan.resetChild(3, true) { moves.add(it) }
        assertEquals(14, plan.day)
        assertEquals(listOf(13, null), moves)
    }

    @Test fun invalidRulesCannotStartANonAdvancingSequence() {
        assertFailsWith<IllegalArgumentException> { Recurrence(interval = 0) }
        assertFailsWith<IllegalArgumentException> { Recurrence(interval = 1000) }
        assertFailsWith<IllegalArgumentException> { Recurrence(RepeatUnit.Weekday, 2) }
        assertFailsWith<IllegalArgumentException> { Recurrence(anchorDay = 32) }
    }
}
