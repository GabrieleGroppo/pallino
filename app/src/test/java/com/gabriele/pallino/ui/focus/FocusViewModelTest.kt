package com.gabriele.pallino.ui.focus

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.FakeTaskRepository
import com.gabriele.pallino.data.FakeTodayRepository
import com.gabriele.pallino.data.FakeTrashRepository
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.sharing.FakeSharingRepository
import com.gabriele.pallino.data.sharing.SpaceMember
import com.gabriele.pallino.data.sharing.SpaceRole
import com.gabriele.pallino.data.sharing.SpaceSharing
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.logic.tasks.ObserveOthersTasks
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class FocusViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val day = LocalDate.of(2026, 11, 25)
    private val home = SpaceId("home")
    private val club = SpaceId("club")
    private val spaces = FakeSpaceRepository(listOf(Space("Home", id = home), Space("Club", id = club)))
    private val tasks = FakeTaskRepository(
        listOf(
            Task(tid(1), home, "Pay the rent", day = day, who = ME),
            Task(tid(2), home, "Fix the bike", day = day, who = "Luca"),
            Task(tid(3), home, "Water the plants", day = day),
            Task(tid(4), club, "Book the room", day = day, who = "Bea"),
            Task(tid(5), club, "Bring the cake", day = day, who = ME),
        ),
    )
    private val settings = FakeSettingsRepository()
    private val sharing = FakeSharingRepository().apply {
        spaces.value = mapOf(club to SpaceSharing(SpaceRole.Member, "m3", "bea", listOf(SpaceMember("m4", "Bea", SpaceRole.Owner), SpaceMember("m3", "Ada", SpaceRole.Member))))
    }

    private fun TestScope.model(): FocusViewModel {
        val model = FocusViewModel(
            tasks, spaces, FakeProjectRepository(), settings, FakeTodayRepository(day), FakeTrashRepository(), Messages(backgroundScope),
            ObserveOthersTasks(spaces, sharing, settings),
        )
        models.put("focus", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun tasksOfOthersAreLeftOutAndTheOwnerCanHaveThemBack() = runTest {
        val model = model()
        // yours and nobody's, in both spaces
        assertEquals(setOf("Pay the rent", "Water the plants", "Bring the cake"), model.uiState.value.ranked.map { it.task.title }.toSet())
        assertEquals(3, model.uiState.value.todayQueue.size)
        // Home is yours: Luca's task comes back; Club is Bea's, hers doesn't
        settings.updateSettings { it.copy(othersTasks = true) }
        runCurrent()
        assertEquals(setOf("Pay the rent", "Fix the bike", "Water the plants", "Bring the cake"), model.uiState.value.ranked.map { it.task.title }.toSet())
    }
}
