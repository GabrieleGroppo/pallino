package me.pallino.ui.focus

import androidx.lifecycle.ViewModelStore
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.FakeTodayRepository
import me.pallino.data.FakeTrashRepository
import me.pallino.data.ME
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.sharing.FakeSharingRepository
import me.pallino.data.sharing.SpaceMember
import me.pallino.data.sharing.SpaceRole
import me.pallino.data.sharing.SpaceSharing
import me.pallino.data.tid
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.tasks.ObserveOthersTasks
import me.pallino.logic.focus.Mood
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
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
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertNull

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
    private val projects = FakeProjectRepository()
    private val sharing = FakeSharingRepository().apply {
        spaces.value = mapOf(club to SpaceSharing(SpaceRole.Member, "m3", "bea", listOf(SpaceMember("m4", "Bea", SpaceRole.Owner), SpaceMember("m3", "Ada", SpaceRole.Member))))
    }

    private val celebrations = Celebrations(Clock.fixed(day.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC))

    /** A Focus that follows the folders' choice ([inFolders]), as before it was free. */
    private fun TestScope.model(inFolders: Boolean = true): FocusViewModel {
        val model = FocusViewModel(
            tasks, spaces, projects, settings, FakeTodayRepository(day), FakeTrashRepository(), Messages(backgroundScope),
            ObserveOthersTasks(spaces, sharing, settings), celebrations, inFolders,
        )
        models.put("focus", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun aFreeFocusRanksEverySpaceWhateverTheFoldersShow() = runTest {
        settings.showInOverviews(home, NO_PROJECT)
        settings.tasksPreferences.value = settings.tasksPreferences.value.copy(spaceDots = true)
        with(model(inFolders = false).uiState.value) {
            assertNull(space)
            assertEquals(false, inbox)
            assertEquals(false, spaceDots)
            assertEquals(setOf(home, club), ranked.map { it.task.space }.toSet())
        }
    }

    @Test fun rankingReviewAndMoodFollowTheProjectInboxAndWholeSpace() = runTest {
        val project = Project(ProjectId("repairs"), home, "Repairs")
        projects.projects.value = listOf(project)
        tasks.tasks.value += Task(tid(6), home, "Fix tap", day = day.minusDays(1), projectId = project.id)
        val model = model()
        settings.showInOverviews(home, project.id.value)
        runCurrent()
        with(model.uiState.value) {
            assertEquals(project, this.project)
            assertEquals(listOf(tid(6)), ranked.map { it.task.id })
            assertEquals(ranked, todayQueue)
            assertEquals(1, pallino.overdue)
        }
        settings.showInOverviews(home, NO_PROJECT)
        runCurrent()
        with(model.uiState.value) {
            assertEquals(true, inbox)
            assertEquals(setOf(tid(1), tid(3)), ranked.map { it.task.id }.toSet())
            assertEquals(ranked, todayQueue)
            assertEquals(0, pallino.overdue)
        }
        settings.showInOverviews(home, null)
        runCurrent()
        assertEquals(3, model.uiState.value.ranked.size)
        settings.showInOverviews(club, project.id.value)
        runCurrent()
        assertNull(model.uiState.value.project)
        assertEquals(listOf(tid(5)), model.uiState.value.ranked.map { it.task.id })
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

    @Test fun aTaskTickedCelebratesAndMakesPallinoHappy() = runTest {
        val model = model()
        assertEquals(Mood.Calm, model.uiState.value.pallino.mood)
        model.onAction(FocusAction.Toggled(tid(1)))
        runCurrent()
        assertEquals(0L, celebrations.current.value?.id)
        assertEquals(Mood.Happy, model.uiState.value.pallino.mood)
        assertEquals(true, model.uiState.value.pallino.justDone)
    }

    @Test fun aCardSwipedDoneCelebratesButNotOneSnoozed() = runTest {
        val model = model()
        val rent = model.uiState.value.tasks.single { it.id == tid(1) }
        model.decide(rent, Decision.Snooze)
        assertNull(celebrations.current.value)
        model.decide(model.uiState.value.tasks.single { it.id == tid(3) }, Decision.Done)
        assertEquals(0L, celebrations.current.value?.id)
        assertEquals(false, celebrations.current.value?.rockets)
    }

    @Test fun anUrgentTaskDoneGetsTheRockets() = runTest {
        tasks.tasks.value = listOf(Task(tid(20), home, "Send the thesis", day = day, prio = 1))
        val model = model()
        model.onAction(FocusAction.Toggled(tid(20)))
        runCurrent()
        assertEquals(true, celebrations.current.value?.rockets)
    }

    @Test fun overdueTasksMakePallinoSad() = runTest {
        tasks.tasks.value = (1..3).map { Task(tid(10 + it), home, "Late $it", day = day.minusDays(1)) }
        val model = model()
        assertEquals(Mood.Sad, model.uiState.value.pallino.mood)
        assertEquals(3, model.uiState.value.pallino.overdue)
    }
}
