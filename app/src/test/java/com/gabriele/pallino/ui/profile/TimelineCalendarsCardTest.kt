package com.gabriele.pallino.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.calendar.PhoneCalendar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TimelineCalendarsCardTest {
    @get:Rule val rule = createComposeRule()

    private val work = PhoneCalendar(CalendarId("work"), "Work", "ada@example.com", 0xFF039BE5.toInt())
    private val birthdays = PhoneCalendar(CalendarId("birthdays"), "Birthdays", "ada@example.com", 0)
    private val phone = PhoneCalendar(CalendarId("phone"), "Phone", "", 0)

    @Test fun withoutAccessItAsksForIt() {
        rule.setContent { TimelineCalendarsCard(false, emptyList(), emptySet(), {}, { _, _ -> }) }
        rule.onNodeWithText("Your calendars on Timeline").assertExists()
        rule.onNodeWithText("Calendars on Timeline").assertDoesNotExist()
    }

    @Test fun eachCalendarOfEachAccountIsTickedOnItsOwn() {
        var shown by mutableStateOf(setOf(work.id))
        rule.setContent {
            TimelineCalendarsCard(true, listOf(birthdays, work, phone), shown, {}) { id, on -> shown = if (on) shown + id else shown - id }
        }
        rule.onNodeWithText("ada@example.com").assertExists()
        rule.onNodeWithText("Work").assertIsOn()
        rule.onNodeWithText("Birthdays").assertIsOff().performClick()
        rule.onNodeWithText("Work").performClick()
        assertEquals(setOf(birthdays.id), shown)
    }

    @Test fun noCalendarsSaysWhereToAddOne() {
        rule.setContent { TimelineCalendarsCard(true, emptyList(), emptySet(), {}, { _, _ -> }) }
        rule.onNodeWithText("There are no calendars on this phone yet", substring = true).assertExists()
    }
}
