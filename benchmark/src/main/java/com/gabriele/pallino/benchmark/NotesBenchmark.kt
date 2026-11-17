package com.gabriele.pallino.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opening Notes on the heavy space, and writing in the heavy note: how long its frames take. */
@RunWith(AndroidJUnit4::class)
class NotesBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    private val profile = CompilationMode.Partial(BaselineProfileMode.Require)

    @Test
    fun openNotes() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = profile,
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = { startApp() },
    ) {
        openNotes()
        scrollNotes()
    }

    @Test
    fun writeInTheHeavyNote() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = profile,
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            startApp()
            openNotes()
            openHeavyNote()
            startWriting()
        },
    ) { typeAndUndo() }
}
