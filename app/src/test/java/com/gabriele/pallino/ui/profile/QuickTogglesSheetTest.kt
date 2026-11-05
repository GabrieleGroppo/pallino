package com.gabriele.pallino.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.TestData
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class QuickTogglesSheetTest {
    @get:Rule val rule = createComposeRule()

    @Test fun allAreOnByDefaultTurnOffOneByOneAndResetTurnsThemOn() {
        val data = TestData()
        assertTrue(data.store.showAddTiles)
        assertTrue(data.store.showShortcutTiles)
        assertTrue(data.store.showKeyboardBar)
        var dismissed = false
        // as on Profile, the sheet gets the settings again after each change
        var under by mutableStateOf(data.store.showAddTiles)
        var shortcuts by mutableStateOf(data.store.showShortcutTiles)
        var above by mutableStateOf(data.store.showKeyboardBar)
        rule.setContent {
            QuickTogglesSheet(under, shortcuts, above, onChange = { u, s, a ->
                data.store.showAddTiles = u
                data.store.showShortcutTiles = s
                data.store.showKeyboardBar = a
                under = data.store.showAddTiles
                shortcuts = data.store.showShortcutTiles
                above = data.store.showKeyboardBar
            }, onDismiss = { dismissed = true })
        }
        rule.onNodeWithText("Under the text").assertIsOn().performClick()
        assertFalse(data.store.showAddTiles)
        assertTrue(data.store.showShortcutTiles)
        assertTrue(data.store.showKeyboardBar)
        rule.onNodeWithText("Under the text").assertIsOff()
        rule.onNodeWithText("Shortcuts").assertIsOn().performClick()
        assertFalse(data.store.showShortcutTiles)
        assertTrue(data.store.showKeyboardBar)
        rule.onNodeWithText("Above the keyboard").performClick()
        assertFalse(data.store.showKeyboardBar)
        rule.onNodeWithText("Reset").performClick()
        assertTrue(data.store.showAddTiles)
        assertTrue(data.store.showShortcutTiles)
        assertTrue(data.store.showKeyboardBar)
        rule.onNodeWithText("Done").performClick()
        assertTrue(dismissed)
    }

    @Test fun theRowOnProfileSaysWhichAreOn() {
        assertEquals("Under the text, shortcuts and above the keyboard", quickTogglesSummary(underText = true, shortcuts = true, aboveKeyboard = true))
        assertEquals("Under the text and above the keyboard", quickTogglesSummary(underText = true, shortcuts = false, aboveKeyboard = true))
        assertEquals("Shortcuts", quickTogglesSummary(underText = false, shortcuts = true, aboveKeyboard = false))
        assertEquals("Off", quickTogglesSummary(underText = false, shortcuts = false, aboveKeyboard = false))
    }
}
