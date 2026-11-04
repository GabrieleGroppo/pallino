package com.gabriele.pallino.ui.welcome

import androidx.compose.ui.test.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenTest {
    @get:Rule val rule = createComposeRule()
    @Test fun onlineConnectsWithoutFirstCreatingALocalProfile() {
        val actions = mutableListOf<WelcomeAction>()
        val connections = mutableListOf<Pair<String, String>>()
        rule.setContent { MaterialTheme {
            WelcomeScreen(WelcomeUiState(isLoading = false), actions::add, Toaster(),
                onConnect = { first, last -> connections += first to last })
        } }
        rule.onNodeWithText("First name").assertDoesNotExist()
        rule.onNodeWithText("Connect to Pallino Cloud").performClick()
        rule.runOnIdle {
            assertEquals(listOf("" to ""), connections)
            assertTrue(actions.isEmpty())
        }
    }

    @Test fun offlineNeedsANameAndPreservesItWhenSwitchingModes() {
        val actions = mutableListOf<WelcomeAction>()
        rule.setContent { MaterialTheme {
            WelcomeScreen(WelcomeUiState(isLoading = false), actions::add, Toaster(),
                onConnect = { _, _ -> error("Offline must not connect") })
        } }
        rule.onNodeWithText("Offline").performClick()
        rule.onNodeWithText("Continue offline").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(actions.isEmpty()) }
        rule.onNodeWithText("First name").performTextInput("Ada")
        rule.onNodeWithText("Last name").performTextInput("Lovelace")
        rule.onNodeWithText("Online").performScrollTo().performClick()
        rule.onNodeWithText("First name").assertDoesNotExist()
        rule.onNodeWithText("Offline").performClick()
        rule.onNodeWithText("Ada").assertExists()
        rule.onNodeWithText("Continue offline").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(WelcomeAction.Started("Ada", "Lovelace")), actions) }
        rule.onNodeWithText("Restore a backup or the demo").assertExists()
    }
}
