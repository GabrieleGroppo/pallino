package me.pallino.logic.tidy

import kotlin.test.Test
import kotlin.test.assertEquals

class TidyReviewTest {
    @Test fun allConflictCombinationsKeepTheOrderAndTheSelectedWinner() {
        val rules = Reading("Read", project = "Book")
        for (mask in 0..255) {
            fun differs(field: TaskField) = mask and (1 shl field.ordinal) != 0
            val ai = Reading("Read",
                10.takeIf { differs(TaskField.Day) }, 0.takeIf { differs(TaskField.Time) },
                20.takeIf { differs(TaskField.Deadline) }, 1.takeIf { differs(TaskField.DeadlineTime) },
                2.takeIf { differs(TaskField.Priority) }, "Home".takeIf { differs(TaskField.Location) },
                "Work".takeIf { differs(TaskField.Space) }, if (differs(TaskField.Project)) "Other" else "Book")
            val review = TidyReview(rules, ai, true, String::equals, String::equals)
            val expected = TaskField.entries.filter { differs(it) || it == TaskField.Project && differs(TaskField.Space) }
            assertEquals(expected, review.disagreements)
            assertEquals(false, review.changes(false))
            assertEquals(expected.isNotEmpty(), review.changes(true))
            assertEquals(false, review.movesProject(false))
            assertEquals(differs(TaskField.Space) || differs(TaskField.Project), review.movesProject(true))
        }
    }

    @Test fun onlyARepeatOrATimeSuppliesAMissingDay() {
        assertEquals(2, tidyDay(2, 0, 7, 4))
        assertEquals(7, tidyDay(null, 0, 7, 4))
        assertEquals(4, tidyDay(null, 0, null, 4))
        assertEquals(null, tidyDay(null, null, null, 4))
    }
}
