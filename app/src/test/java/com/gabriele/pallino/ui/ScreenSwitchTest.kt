package com.gabriele.pallino.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Going from one screen to another: the one going away fades at full size, whatever the next one shows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
class ScreenSwitchTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theScreenGoingAwayKeepsTheWholeWindowWhileTheNextOneHasNothingYet() {
        // Profile shows nothing until its data is there
        var screen by mutableStateOf("add")
        rule.setContent {
            ScreenSwitch(screen) { s -> if (s == "add") Box(Modifier.fillMaxSize().testTag("add")) }
        }
        val window = rule.onRoot().getBoundsInRoot()
        rule.mainClock.autoAdvance = false
        screen = "profile"
        // through the fade, a couple of frames at a time, until just before the screen going away is gone
        repeat(8) {
            rule.mainClock.advanceTimeBy(32)
            assertEquals(window, rule.onNodeWithTag("add").getBoundsInRoot())
        }
    }
}
