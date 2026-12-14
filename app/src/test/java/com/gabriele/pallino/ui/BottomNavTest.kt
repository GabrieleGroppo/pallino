package com.gabriele.pallino.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.ui.theme.PallinoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The tabs at the bottom, on a phone: each has its share of the bar, side by side. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class BottomNavTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theTabsShareTheBarsWidthWhenItFillsTheScreen() {
        rule.setContent { PallinoTheme { BottomNav(NavTab.Focus, Color.Gray, Color.Black, {}, Modifier.fillMaxWidth()) } }
        val lefts = listOf("Focus", "Timeline", "Tasks", "Notes").map { rule.onNodeWithText(it).getBoundsInRoot() }
        lefts.zipWithNext().forEach { (a, b) -> assertEquals(103f, (b.left - a.left).value, 1f) }
        lefts.forEach { assert(it.right - it.left <= 103.dp) }
    }
}
