package com.gabriele.pallino.ui.capture

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.logic.tasks.Prettified
import com.gabriele.pallino.ui.theme.header
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrettifyCardScreenTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 10)
    private val monday = LocalDate.of(2026, 12, 14)
    private val written = "comprare il regalo per anna per lunedì"
    // "per lunedì": a day for the rules, a deadline for the AI
    private val rules = Task(TaskId.new(), SpaceId.new(), "Comprare il regalo per anna per", day = monday)
    private val prettified = Prettified(
        written, Prettified.readingOf(rules), TaskReading("Compra il regalo per Anna", deadline = monday),
    )

    @Test fun theAiReadingComesFirstAndAsWrittenIsATapAway() {
        rule.setContent {
            var aiWins by remember { mutableStateOf(true) }
            PrettifyCard(prettified.applyTo(rules, aiWins), aiWins, Space("S").header, today, onChoice = { aiWins = it })
        }
        rule.onNodeWithText("Compra il regalo per Anna").assertExists()
        rule.onNodeWithText("Deadline", substring = true).assertExists()
        rule.onNodeWithText("AI").assertIsSelected()

        rule.onNodeWithText("As written").performClick()
        rule.onNodeWithText("As written").assertIsSelected()
        rule.onNodeWithText("Comprare il regalo per anna per").assertExists()
        rule.onAllNodesWithText("Compra il regalo per Anna").assertCountEquals(0)
        rule.onAllNodesWithText("Deadline", substring = true).assertCountEquals(0)
    }

    @Test fun nothingIsSaidTwice() {
        rule.setContent { PrettifyCard(prettified.applyTo(rules, true), true, Space("S").header, today, onChoice = {}) }
        // only the task and the two readings to pick from: no headings, nor the two readings side by side
        listOf("Send adds it like this", "otherwise than the rules", "rules ", "AI none").forEach {
            rule.onAllNodesWithText(it, substring = true).assertCountEquals(0)
        }
        rule.onAllNodesWithText("Compra il regalo per Anna").assertCountEquals(1)
    }

    @Test fun anotherSpaceAndItsProjectAreSaidWithTheRest() {
        rule.setContent { PrettifyCard(prettified.applyTo(rules, true), true, Space("S").header, today, where = "University › Tesi", onChoice = {}) }
        rule.onNodeWithText("Deadline Mon 14 Dec · University › Tesi").assertExists()
    }
}
