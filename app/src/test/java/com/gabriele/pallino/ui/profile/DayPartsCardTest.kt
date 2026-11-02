package com.gabriele.pallino.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.settings.DayParts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class DayPartsCardTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsTheThreeTimesAndEachOpensTheClock() {
        var parts by mutableStateOf(DayParts(evening = LocalTime.of(20, 30)))
        rule.setContent { DayPartsCard(parts) { parts = it } }
        rule.onNodeWithContentDescription("Morning at 10:00. Change the time").assertExists()
        rule.onNodeWithContentDescription("Afternoon at 16:00. Change the time").assertExists()
        rule.onNodeWithContentDescription("Evening at 20:30. Change the time").performClick()
        // the clock opens on that time: Cancel leaves it, Set keeps what the clock shows
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Set").assertDoesNotExist()
        rule.onNodeWithContentDescription("Evening at 20:30. Change the time").performClick()
        rule.onNodeWithText("Set").performClick()
        assertEquals(DayParts(evening = LocalTime.of(20, 30)), parts)
    }

    @Test fun profilesChangeIsWhatAddWritesWith() = runBlocking {
        val data = TestData()
        val mine = DayParts(LocalTime.of(9, 0), LocalTime.of(15, 30), LocalTime.of(20, 0))
        data.container.settings.updateSettings { it.copy(dayParts = mine) }
        assertEquals(mine, data.store.dayParts)
        assertEquals(mine, data.container.settings.observeSettings().first().dayParts)
        assertEquals(mine, data.container.settings.observeCapturePreferences().first().dayParts)
    }
}
