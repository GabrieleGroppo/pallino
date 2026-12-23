package me.pallino.ui.capture

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.NewTask
import me.pallino.PallinoApp
import me.pallino.data.store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app, opened by the launcher's New task shortcut or the widget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NewTaskScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    @Test fun theSheetIsReadyToWriteTheTask() {
        app.store.firstName = "Ada"
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use {
            rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("The new task") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
