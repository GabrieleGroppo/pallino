package com.gabriele.pallino.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** What a task's text is read as, and where, for Add to colour it as it is typed. */
class TaskMarksTest {
    private val now = LocalDateTime.of(2026, 12, 1, 9, 0)

    private fun marked(text: String): List<Pair<TaskMark, String>> =
        TaskParse(text, now = now).marks.map { (mark, range) -> mark to text.substring(range) }.sortedBy { text.indexOf(it.second) }

    @Test fun eachShortcutIsMarkedWhereItIsWritten() {
        assertEquals(
            listOf(
                TaskMark.Day to "tomorrow", TaskMark.Time to "at 5pm", TaskMark.Priority to "!!!", TaskMark.Tag to "#docs",
                TaskMark.Project to "&paperwork", TaskMark.Person to "@luca", TaskMark.Duration to "~30m",
            ),
            marked("Call the notary tomorrow at 5pm !!! #docs &paperwork @luca ~30m"),
        )
    }

    @Test fun aReminderADeadlineAndARepeatAreTheirOwn() {
        val marks = marked("Pay rent every month by friday ;evening").map { it.first }.toSet()
        assertEquals(setOf(TaskMark.Repeat, TaskMark.Deadline, TaskMark.Reminder), marks)
    }

    @Test fun plainWordsAreNotMarked() {
        assertEquals(emptyList<Pair<TaskMark, String>>(), marked("Water the plants"))
    }
}
