package me.pallino.ui.timeline

import androidx.lifecycle.ViewModelStore
import me.pallino.data.FakeCalendarRepository
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.FakeTodayRepository
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.calendar.CalendarEvent
import me.pallino.data.calendar.CalendarId
import me.pallino.data.calendar.PhoneCalendar
import me.pallino.data.tid
import me.pallino.logic.tasks.ObserveOthersTasks
import me.pallino.logic.timeline.TimelineItem
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import me.pallino.logic.mondayOf

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val day = TimelineSamples.day

    private class Repositories(day: java.time.LocalDate) {
        val tasks = FakeTaskRepository(TimelineSamples.tasks)
        val spaces = FakeSpaceRepository(TimelineSamples.spaces)
        val projects = FakeProjectRepository(listOf(TimelineSamples.thesis))
        val settings = FakeSettingsRepository()
        val today = FakeTodayRepository(day, now = day.atTime(11, 40))
    }

    private lateinit var messages: Messages

    private fun TestScope.model(r: Repositories, calendars: FakeCalendarRepository? = null, othersTasks: ObserveOthersTasks? = null): TimelineViewModel {
        messages = Messages(backgroundScope)
        val model = TimelineViewModel(r.tasks, r.spaces, r.projects, r.settings, r.today, messages, calendars, othersTasks)
        models.put("timeline", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun todayHoldsEverySpaceFromTheTopDown() = runTest {
        val model = model(Repositories(day))
        val s = model.uiState.value
        assertEquals(day, s.plan.day)
        // three spaces on one line, the earliest first
        assertEquals(setOf("University", "Personal", "Rotaract"), s.plan.blocks.map { s.spaces.getValue(it.task.space).name }.toSet())
        assertEquals(listOf(tid(1), tid(2), tid(3), tid(4), tid(5), tid(6), tid(7), tid(8)), s.plan.blocks.map { it.task.id })
        assertTrue(s.plan.timeline.any { it is TimelineItem.Now })
        assertEquals(listOf(tid(9), tid(10), tid(11)), s.plan.anytime.map { it.id })
        // the days from today on, each with what is open on it
        assertEquals(listOf(10, 2, 1, 0, 0, 0, 0), (0..6L).map { s.openOn(day.plusDays(it)) })
    }

    @Test fun anotherDayAndBackToToday() = runTest {
        val r = Repositories(day)
        val model = model(r)
        model.onAction(TimelineAction.DayPicked(day.plusDays(1)))
        runCurrent()
        var s = model.uiState.value
        assertEquals(day.plusDays(1), s.plan.day)
        assertEquals(listOf("Board meeting"), s.plan.blocks.map { it.task.title })
        assertFalse(s.plan.timeline.any { it is TimelineItem.Now })
        // what was left behind is today's, not every day's
        assertEquals(listOf("Groceries"), s.plan.anytime.map { it.title })
        model.onAction(TimelineAction.DayPicked(day))
        runCurrent()
        assertEquals(day, model.uiState.value.plan.day)
        // a new day starts on today, whatever was picked the day before
        model.onAction(TimelineAction.DayPicked(day.plusDays(1)))
        r.today.today.value = day.plusDays(2)
        r.today.now.value = day.plusDays(2).atTime(8, 0)
        runCurrent()
        s = model.uiState.value
        assertEquals(day.plusDays(2), s.plan.day)
        assertEquals(listOf("Exam: Distributed systems"), s.plan.blocks.map { it.task.title })
    }

    @Test fun besideTheTasksItIsNarrowedAsTheyAre() = runTest {
        val model = model(Repositories(day))
        val all = model.uiState.value.plan
        model.onAction(TimelineAction.Narrowed(TimelineSamples.university.id, null))
        runCurrent()
        var s = model.uiState.value
        assertEquals(TimelineSamples.university, s.space)
        assertNull(s.project)
        assertEquals(listOf(tid(10), tid(2)), s.plan.tasks.map { it.id })
        assertEquals(all.blocks.map { it.task.id }, s.plan.blocks.map { it.task.id }) // the others are there, faint
        assertEquals(6, s.plan.blocks.size - s.plan.blocks.count { !it.elsewhere } - 1)
        // a project, with no space chosen
        model.onAction(TimelineAction.Narrowed(null, setOf(TimelineSamples.thesis.id)))
        runCurrent()
        s = model.uiState.value
        assertNull(s.space)
        assertEquals(TimelineSamples.thesis, s.project)
        assertEquals(listOf(tid(2)), s.plan.tasks.map { it.id })
        assertEquals(mapOf(day to 1), s.open)
        model.onAction(TimelineAction.Narrowed(null, null))
        runCurrent()
        assertEquals(all, model.uiState.value.plan)
    }

    @Test fun theOtherSpacesTakeTheirTimeOnTheLineOfTheOneChosen() = runTest {
        val model = model(Repositories(day))
        assertNull(model.uiState.value.space)
        val all = model.uiState.value.plan.timeline
        model.onAction(TimelineAction.Narrowed(TimelineSamples.university.id, null))
        runCurrent()
        var s = model.uiState.value
        assertEquals(TimelineSamples.university, s.space)
        // the whole space, with the others only taking their time
        assertEquals(listOf(tid(10), tid(2)), s.plan.tasks.map { it.id })
        assertEquals(listOf(tid(1), tid(3), tid(4), tid(5), tid(6), tid(7), tid(8)), s.plan.blocks.filter { it.elsewhere }.map { it.task.id })
        assertEquals(all.filter { it !is TimelineItem.Block }, s.plan.timeline.filter { it !is TimelineItem.Block })
        // and so for the dots of the days
        assertEquals(listOf(2, 0, 1, 0, 0, 0, 0), (0..6L).map { s.openOn(day.plusDays(it)) })
        // a space that is gone shows all of them
        model.onAction(TimelineAction.Narrowed(SpaceId("gone"), null))
        runCurrent()
        s = model.uiState.value
        assertNull(s.space)
        assertEquals(all, s.plan.timeline)
    }

    @Test fun aProjectNarrowsThePlanAndTheDotsButKeepsTheOtherBlocks() = runTest {
        val model = model(Repositories(day))
        val all = model.uiState.value.plan
        model.onAction(TimelineAction.Narrowed(TimelineSamples.university.id, setOf(TimelineSamples.thesis.id)))
        runCurrent()
        val s = model.uiState.value
        assertEquals(TimelineSamples.thesis, s.project)
        assertEquals(listOf(tid(2)), s.plan.tasks.map { it.id })
        assertEquals(90, s.plan.plannedMinutes)
        assertEquals(mapOf(day to 1), s.open)
        assertEquals(all.blocks.map { it.task.id }, s.plan.blocks.map { it.task.id })
    }

    @Test fun tickingStaysOnTheTimelineWithUndo() = runTest {
        val r = Repositories(day)
        val model = model(r)
        model.onAction(TimelineAction.Toggled(tid(3)))
        runCurrent()
        val call = model.uiState.value.plan.blocks.single { it.task.id == tid(3) }
        assertTrue(call.task.done)
        assertEquals("“Call the bank” done", messages.current.value?.text)
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertFalse(r.tasks.tasks.value.single { it.id == tid(3) }.done)
    }

    @Test fun theEventsOfTheCalendarsChosenAreOnTheLineInEverySpace() = runTest {
        val work = PhoneCalendar(CalendarId("work"), "Work", "ada@example.com", 0xFF039BE5.toInt())
        val family = PhoneCalendar(CalendarId("family"), "Family", "ada@example.com", 0xFF33B679.toInt())
        val seminar = CalendarEvent("1", work.id, "Seminar", day.atTime(16, 0), day.atTime(17, 30))
        val dinner = CalendarEvent("2", family.id, "Dinner at Nonna's", day.plusDays(1).atTime(20, 0), day.plusDays(1).atTime(22, 0))
        val holiday = CalendarEvent("3", work.id, "Holiday", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true)
        val calendars = FakeCalendarRepository(listOf(work, family), listOf(seminar, dinner, holiday))
        val r = Repositories(day)
        val model = model(r, calendars)
        // none chosen: only the tasks
        assertTrue(model.uiState.value.plan.events.isEmpty())
        r.settings.updateSettings { it.copy(timelineCalendars = setOf(work.id)) }
        runCurrent()
        var s = model.uiState.value
        assertEquals(listOf("Seminar"), s.plan.events.map { it.event.title })
        assertEquals(listOf("Holiday"), s.plan.allDay.map { it.title })
        assertEquals(mapOf(work.id to "Work"), s.calendarNames)
        // asked for the week of the day shown, Monday to Sunday, not one day at a time
        assertEquals(mondayOf(day) to mondayOf(day).plusDays(6), calendars.askedDays)
        // they are in every space: not a space's, but their time is taken
        model.onAction(TimelineAction.Narrowed(SpaceId("university"), null))
        runCurrent()
        assertEquals(listOf("Seminar"), model.uiState.value.plan.events.map { it.event.title })
        // the next day, with the other calendar too
        r.settings.updateSettings { it.copy(timelineCalendars = setOf(work.id, family.id)) }
        model.onAction(TimelineAction.DayPicked(day.plusDays(1)))
        runCurrent()
        s = model.uiState.value
        assertEquals(listOf("Dinner at Nonna's"), s.plan.events.map { it.event.title })
        assertTrue(s.plan.allDay.isEmpty())
        // access taken away in the phone's settings: Timeline, seen again, reads it again and has no events
        calendars.access.value = false
        model.onAction(TimelineAction.Resumed)
        runCurrent()
        assertEquals(1, calendars.asked)
        assertTrue(model.uiState.value.plan.events.isEmpty())
    }

    @Test fun someoneElsesTasksAreNotOnTheirDayNorTakingTime() = runTest {
        val r = Repositories(day)
        // lunch with Marta and watering the plants are Marta's to do
        r.tasks.tasks.value = r.tasks.tasks.value.map {
            when (it.id) {
                tid(4) -> it.copy(who = "Marta")
                tid(11) -> it.copy(who = "Marta")
                else -> it
            }
        }
        val model = model(r, othersTasks = ObserveOthersTasks(r.spaces, null, r.settings))
        var s = model.uiState.value
        assertFalse(s.plan.blocks.any { it.task.id == tid(4) })
        assertFalse(s.plan.anytime.any { it.id == tid(11) })
        assertEquals(8, s.openOn(day))
        // the user owns every space here: with others' tasks on, they are back
        r.settings.updateSettings { it.copy(othersTasks = true) }
        runCurrent()
        s = model.uiState.value
        assertTrue(s.plan.blocks.any { it.task.id == tid(4) })
        assertTrue(s.plan.anytime.any { it.id == tid(11) })
    }

    @Test fun aDayGoneByShowsWhatWasPlannedOnItAndItsDotsAreThere() = runTest {
        val r = Repositories(day)
        val before = day.minusDays(9)
        r.tasks.tasks.value = r.tasks.tasks.value + listOf(
            Task(tid(40), SpaceId("personal"), "Old errand", day = before, done = true),
            Task(tid(41), SpaceId("personal"), "Old call", day = before, time = "10:00 AM"),
        )
        val calendars = FakeCalendarRepository(emptyList(), emptyList())
        val model = model(r, calendars)
        r.settings.updateSettings { it.copy(timelineCalendars = setOf(CalendarId("work"))) }
        // a dot on that day for what was left open on it
        assertEquals(1, model.uiState.value.openOn(before))
        model.onAction(TimelineAction.DayPicked(before))
        runCurrent()
        val s = model.uiState.value
        assertEquals(before, s.plan.day)
        assertEquals(listOf("Old errand"), s.plan.anytime.map { it.title })
        assertEquals(listOf("Old call"), s.plan.blocks.map { it.task.title })
        // nor is it today's: no Now on it, and what is left behind is today's
        assertFalse(s.plan.timeline.any { it is TimelineItem.Now })
        // its week's events
        assertEquals(mondayOf(before) to mondayOf(before).plusDays(6), calendars.askedDays)
    }
}
