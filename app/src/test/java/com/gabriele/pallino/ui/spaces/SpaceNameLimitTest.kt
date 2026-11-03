package com.gabriele.pallino.ui.spaces

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import com.gabriele.pallino.data.TestData
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SpaceNameLimitTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theNameFieldStopsAtFortyCharacters() {
        val data = TestData()
        rule.setContent { SpaceRoute(SpaceViewModel.factory(data.container, NEW_SPACE), NEW_SPACE, onBack = {}) }
        val field = rule.onNodeWithContentDescription("Space name")
        val full = "x".repeat(40)

        field.performTextInput(full)
        field.assertTextEquals(full)

        field.performTextInput("y")
        field.assertTextEquals(full)
    }
}
