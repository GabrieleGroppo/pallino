package com.gabriele.pallino.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Baseline Profile: the code of starting, of Notes and of a heavy note, compiled ahead of time on install.
 * `./gradlew :app:generatePlayReleaseBaselineProfile` runs it and writes app/src/playRelease/generated/baselineProfiles.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(PACKAGE, includeInStartupProfile = true) {
        startApp()
        openNotes()
        scrollNotes()
        openHeavyNote()
        scrollNote()
        device.pressBack()
    }
}
