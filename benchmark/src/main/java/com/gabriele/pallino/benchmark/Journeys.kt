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
    device.waitFor(By.text(HEAVY_NOTE), "the heavy note's card")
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
    device.waitFor(By.text(HEAVY_NOTE), "the heavy note's card").click()
    device.waitFor(By.desc("More: export, delete"), "the note's page")
}

/** Down the preview of the open note and back up. */
fun MacrobenchmarkScope.scrollNote() {
    device.waitFor(By.scrollable(true), "the note's preview")
    repeat(4) { swipe(up = true) }
    repeat(4) { swipe(up = false) }
    device.waitForIdle()
}

/** Edit on the open note, with the cursor in its text. */
fun MacrobenchmarkScope.startWriting() {
    (device.findObject(By.text("Edit")) ?: device.waitFor(By.desc("Edit"), "the Edit button")).click()
    val fields = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), 10_000).orEmpty()
    check(fields.size >= 2) { "The note's text field isn't there" }
    fields.last().click()
    device.waitForIdle()
}

/** Ten letters typed and taken away again, one key at a time: the note stays as it was. */
fun MacrobenchmarkScope.typeAndUndo() {
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_A + it) }
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_DEL) }
    device.waitForIdle()
}
