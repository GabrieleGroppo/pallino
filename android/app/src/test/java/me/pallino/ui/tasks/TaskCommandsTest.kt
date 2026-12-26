package me.pallino.ui.tasks

import me.pallino.data.*
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** What ticking and starting a task do wherever tasks are listed. */
@OptIn(ExperimentalCoroutinesApi::class)
class TaskCommandsTest {
    private val day = LocalDate.of(2026, 11, 3)

    private val now = day.atTime(14, 58)
    private val chapter = Task(tid(1), PERSONAL, "Revise chapter 3", day = day, time = "3:00 PM")
    private val stamps = Task(tid(2), PERSONAL, "Buy stamps", day = day)
    private val tasks = FakeTaskRepository(listOf(chapter, stamps))
    private val celebrations = Celebrations()
    private lateinit var messages: Messages

    private fun TestScope.commands(): TaskCommands {
        messages = Messages(backgroundScope)
        return TaskCommands(tasks, messages, celebrations = celebrations)
    }

    private fun task(id: TaskId) = tasks.tasks.value.single { it.id == id }

    @Test fun startingByHandAndBackWithUndo() = runTest {
        val commands = commands()
        commands.toggleStarted(stamps, now)
        assertTrue(task(stamps.id).started)
        assertEquals("“Buy stamps” in progress", messages.current.value?.text)
        commands.toggleStarted(task(stamps.id), now)
        assertFalse(task(stamps.id).started)
        assertEquals("“Buy stamps”: to do", messages.current.value?.text)
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertTrue(task(stamps.id).started)
    }

    @Test fun oneInProgressByItsTimeStaysSo() = runTest {
        commands().toggleStarted(chapter, day.atTime(16, 0))
        assertFalse(task(chapter.id).started)
        assertEquals("“Revise chapter 3” is in progress since 3:00 PM", messages.current.value?.text)
    }

    @Test fun tickingATaskCelebratesAndUntickingItDoesNot() = runTest {
        val commands = commands()
        suspend fun tick(t: Task) = commands.tick(t, tasks.tasks.value, listOf(t.id), hideDone = false, today = day) { tasks.toggle(t.id) }
        tick(stamps)
        val first = celebrations.current.value
        assertNotNull(first)
        celebrations.shown(first!!.id)
        tick(task(stamps.id))
        assertNull(celebrations.current.value)
    }
}
