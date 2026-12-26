package me.pallino.benchmark

import android.view.KeyEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** The app as the Play Store has it. */
const val PACKAGE = "it.gabrielegroppo.pallino"

/** The heavy note of android/demo/pallino-heavy.json: 150 KB of formulas. */
const val HEAVY_NOTE = "Analisi – appunti"

/** What [selector] finds on screen within [timeout], or a failure that says what is missing. */
fun UiDevice.waitFor(selector: BySelector, what: String, timeout: Long = 15_000): UiObject2 =
    wait(Until.findObject(selector), timeout)
        ?: error("Not on screen: $what. Set the app up and import android/demo/pallino-heavy.json first (android/benchmark/BENCHMARK.md).")

/** The app open on its list of tasks, with a user: what every journey starts from. */
fun MacrobenchmarkScope.startApp() {
    pressHome()
    startActivityAndWait()
    device.waitFor(By.desc("Write a task, or find anything"), "the line under the tasks")
}

/** The notes, a swipe to the left of the tasks, with the heavy one on screen. */
fun MacrobenchmarkScope.openNotes() {
    val y = device.displayHeight * 3 / 4
    device.swipe(device.displayWidth * 4 / 5, y, device.displayWidth / 20, y, 12)
    device.waitFor(By.textContains(HEAVY_NOTE), "the heavy note's row")
}

/** Down the list of the notes and back up. */
fun MacrobenchmarkScope.scrollNotes() {
    device.waitFor(By.scrollable(true), "the list of the notes")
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
    device.waitFor(By.textContains(HEAVY_NOTE), "the heavy note's row").click()
    device.waitFor(By.desc("More"), "the note's page")
}

/** Down the open note and back up. */
fun MacrobenchmarkScope.scrollNote() {
    device.waitFor(By.scrollable(true), "the note's text")
    repeat(4) { swipe(up = true) }
    repeat(4) { swipe(up = false) }
    device.waitForIdle()
}

/** The cursor in the open note's text, which is written where it is read: a tap on a line in sight. */
fun MacrobenchmarkScope.startWriting() {
    val fields = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), 10_000).orEmpty()
    check(fields.isNotEmpty()) { "The note's text field isn't there" }
    val shown = fields.last().visibleBounds
    device.click(shown.left + 24, shown.top + 24)
    device.waitForIdle()
}

/** Ten letters typed and taken away again, one key at a time: the note stays as it was. */
fun MacrobenchmarkScope.typeAndUndo() {
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_A + it) }
    repeat(10) { device.pressKeyCode(KeyEvent.KEYCODE_DEL) }
    device.waitForIdle()
}
