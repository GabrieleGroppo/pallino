package com.gabriele.pallino.data.focus.local

import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration
import java.time.Instant

/** The pomodoro outlasts the app being closed: written at once, read back by the next start, nothing kept when stopped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilePomodoroRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "pomodoro.json")
    private fun repository() = FilePomodoroRepository(file, Dispatchers.Unconfined)
    private val lengths = PomodoroLengths(50, 10)
    private val running = PomodoroTimer.Running(Instant.parse("2026-11-23T09:00:00.123Z"), lengths)

    @Test fun thereIsNoneAtFirst() = runTest {
        assertEquals(PomodoroTimer.Stopped, repository().getTimer())
    }

    @Test fun aRunningOrPausedOneIsReadBackWhole() = runTest {
        repository().setTimer(running)
        // by another repository, as after the app is closed
        assertEquals(running, repository().getTimer())
        val paused = PomodoroTimer.Paused(Duration.ofSeconds(754, 250_000_000), lengths)
        repository().setTimer(paused)
        assertEquals(paused, repository().getTimer())
    }

    @Test fun stoppedLeavesNoFile() = runTest {
        val pomodoro = repository()
        pomodoro.setTimer(running)
        pomodoro.setTimer(PomodoroTimer.Stopped)
        assertEquals(PomodoroTimer.Stopped, repository().getTimer())
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }

    @Test fun whatIsUnreadableOrFromALaterVersionIsNone() = runTest {
        file.writeText("{not json")
        assertEquals(PomodoroTimer.Stopped, repository().getTimer())
        file.writeText("""{"version":2,"state":"running","startedAt":1,"focus":25,"break":5}""")
        assertEquals(PomodoroTimer.Stopped, repository().getTimer())
    }

    @Test fun eachChangeIsSeen() = runTest {
        val pomodoro = repository()
        val seen = mutableListOf<PomodoroTimer>()
        val watching = launch(UnconfinedTestDispatcher(testScheduler)) { pomodoro.observeTimer().take(3).toList(seen) }
        pomodoro.setTimer(running)
        pomodoro.setTimer(PomodoroTimer.Stopped)
        watching.join()
        assertEquals(listOf(PomodoroTimer.Stopped, running, PomodoroTimer.Stopped), seen)
    }
}
