package com.gabriele.pallino.data

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpaceSchedulesTest {
    private val monday = LocalDateTime.of(2026, 11, 2, 10, 0)
    private val rule = SpaceSchedule(id = "morning", space = sid(0), days = setOf(DayOfWeek.MONDAY), start = LocalTime.of(9, 0), end = LocalTime.of(12, 0))

    @Test fun weekdaysAndBoundariesAreRespectedAndRulesCanBeDisabled() {
        assertTrue(rule.matches(monday.withHour(9)))
        assertTrue(rule.matches(monday.withHour(11).withMinute(59)))
        assertFalse(rule.matches(monday.withHour(12)))
        assertFalse(rule.matches(monday.plusDays(1)))
        assertFalse(rule.copy(enabled = false).matches(monday))
        assertFalse(rule.copy(start = rule.end).matches(monday))
        assertTrue(rule.copy(allDay = true).matches(monday.withHour(23)))
    }

    @Test fun overnightUsesTheStartDaysAndStopsAtTheEndTime() {
        val night = rule.copy(start = LocalTime.of(22, 0), end = LocalTime.of(6, 0))
        assertTrue(night.matches(monday.withHour(23)))
        assertTrue(night.matches(monday.plusDays(1).withHour(5)))
        assertFalse(night.matches(monday.plusDays(1).withHour(6)))
        assertFalse(night.matches(monday.plusDays(1).withHour(23)))
        assertFalse(night.matches(monday.withHour(5)))
    }

    @Test fun explicitRulesWinOverTheClassifierAndFirstMatchingRuleWins() {
        var preferences = SpaceOpeningPreferences(enabled = true, learnHabits = true)
        repeat(4) { preferences = preferences.record(sid(1), monday) }
        assertEquals(sid(1), preferences.choose(monday, setOf(sid(0), sid(1))))
        preferences = preferences.copy(rules = listOf(rule, rule.copy(id = "second", space = sid(1))))
        assertEquals(sid(0), preferences.choose(monday, setOf(sid(0), sid(1))))
        assertEquals(sid(1), preferences.choose(monday, setOf(sid(1))))
        assertNull(preferences.copy(enabled = false).choose(monday, setOf(sid(0), sid(1))))
    }

    @Test fun sparseOrUncertainLearningAbstainsAndCountersStayBounded() {
        var preferences = SpaceOpeningPreferences(enabled = true, learnHabits = true)
        repeat(3) { preferences = preferences.record(sid(1), monday) }
        assertNull(preferences.choose(monday, setOf(sid(0), sid(1))))
        preferences = preferences.record(sid(0), monday).record(sid(0), monday)
        assertNull(preferences.choose(monday, setOf(sid(0), sid(1))))
        repeat(2000) { preferences = preferences.record(sid(1), monday) }
        assertEquals(1000, preferences.habits.single { it.space == sid(1) }.count)
        assertEquals(2, preferences.habits.size)
        assertEquals(sid(1), preferences.choose(monday.withHour(11), setOf(sid(0), sid(1))))
        assertNull(preferences.choose(monday.plusDays(1), setOf(sid(0), sid(1))))
    }

    @Test fun settingsRoundTripAndMalformedDataDefaultsToOff() {
        val preferences = SpaceOpeningPreferences(true, true, listOf(rule), listOf(SpaceHabit(sid(1), DayOfWeek.MONDAY, 10, 4)))
        assertEquals(preferences, SpaceOpeningPreferences.read(preferences.encode()))
        assertEquals(SpaceOpeningPreferences(), SpaceOpeningPreferences.read(null))
        assertEquals(SpaceOpeningPreferences(), SpaceOpeningPreferences.read("bad json"))
    }
}
