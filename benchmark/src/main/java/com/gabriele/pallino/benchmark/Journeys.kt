package com.gabriele.pallino.benchmark

import android.view.KeyEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** The app as the Play Store has it. */
const val PACKAGE = "it.gabrielegroppo.pallino"

/** The heavy note of demo/pallino-heavy.json: 150 KB of formulas. */
const val HEAVY_NOTE = "Analisi – appunti"

/** What [selector] finds on screen within [timeout], or a failure that says what is missing. */
fun UiDevice.waitFor(selector: BySelector, what: String, timeout: Long = 15_000): UiObject2 =
    wait(Until.findObject(selector), timeout)
        ?: error("Not on screen: $what. Set the app up and import demo/pallino-heavy.json first (benchmark/BENCHMARK.md).")

/** The app open on Tasks, with a user: what every journey starts from. */
fun MacrobenchmarkScope.startApp() {
    pressHome()
    startActivityAndWait()
    device.waitFor(By.text("Notes"), "the bottom bar")
}

/** Notes, with the cards of the heavy space on screen. */
fun MacrobenchmarkScope.openNotes() {
    device.waitFor(By.text("Notes"), "the Notes tab").click()
    device.waitFor(By.desc(HEAVY_NOTE), "the heavy note's card")
}

/** Down the grid of Notes and back up. */
fun MacrobenchmarkScope.scrollNotes() {
    device.waitFor(By.scrollable(true), "the grid")
    repeat(3) { swipe(up = true) }
    repeat(3) { swipe(up = false) }
    device.waitForIdle()
}

/**
 * A quick swipe across the middle of the screen: [up] scrolls down the page. Not UiObject2.fling, which waits for a
 * scroll event Compose doesn't send, five seconds each time.
 */
private fun MacrobenchmarkScope.swipe(up: Boolean) {
    val x = device.displayWidth / 2
    val low = device.displayHeight * 3 / 4
    val high = device.displayHeight / 3
    if (up) device.swipe(x, low, x, high, 8) else device.swipe(x, high, x, low, 8)
    Thread.sleep(300)
}

/** The heavy note's page, from Notes. */
fun MacrobenchmarkScope.openHeavyNote() {
    // a note's card is called by its name, which isn't shown over its text
    device.waitFor(By.desc(HEAVY_NOTE), "the heavy note's card").click()
    device.waitFor(By.desc("More: export, delete"), "the note's page")
}

/** Down the preview of the open note and back up. */
fun MacrobenchmarkScope.scrollNote() {
    device.waitFor(By.scrollable(true), "the note's preview")
    repeat(4) { swipe(up = true) }
    repeat(4) { swipe(up = false) }
    device.waitForIdle()
}

/**
 * The cursor in the open note's text, which opens ready to be written in (Live): a tap on the first line in sight that
 * a formula or a block doesn't take.
 */
fun MacrobenchmarkScope.startWriting() {
    val fields = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), 10_000).orEmpty()
    check(fields.isNotEmpty()) { "The note's text field isn't there" }
    val shown = fields.last().visibleBounds
    // a tap on a formula or a block opens its editor: closed, and a tap a little lower
    for (lower in 0 until 4) {
        device.click(shown.left + 24, shown.top + 24 + lower * 150)
        device.waitForIdle()
        val panel = device.wait(Until.findObject(By.desc("Done")), 1_000) ?: return
        panel.click()
        device.waitForIdle()
    }
    error("Every line tapped opened an editor")
}

/** Ten letters typed and taken away again, one key at a time: the note stays as it was. */
fun MacrobenchmarkScope.typeAndUndo() {
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_A + it) }
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_DEL) }
    device.waitForIdle()
}
