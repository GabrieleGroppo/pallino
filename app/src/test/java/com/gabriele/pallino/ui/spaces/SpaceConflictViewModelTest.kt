package com.gabriele.pallino.ui.spaces

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSpaceConflictRepository
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import com.gabriele.pallino.logic.spaces.ProjectMove
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaceConflictViewModelTest {
    private val models = ViewModelStore()
    private val uni = SpaceNameConflict(SpaceId("a"), "Uni", SpaceId("b"), "Uni 2")
    private val work = SpaceNameConflict(SpaceId("c"), "Work", SpaceId("d"), "Work 2")
    private lateinit var messages: Messages

    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private fun TestScope.model(repository: FakeSpaceConflictRepository, projects: List<Project> = emptyList()): SpaceConflictViewModel {
        messages = Messages(backgroundScope)
        val model = SpaceConflictViewModel(repository, FakeProjectRepository(projects), messages, backgroundScope)
        models.put("conflicts", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun asksOneAtATime() = runTest {
        val repository = FakeSpaceConflictRepository(listOf(uni, work))
        val model = model(repository)
        assertEquals(uni, model.uiState.value.conflict)
        model.onAction(SpaceConflictAction.KeepBoth(uni))
        runCurrent()
        assertEquals(work, model.uiState.value.conflict)
        assertTrue(repository.merged.isEmpty())
    }

    @Test fun saysWhatAMergeWouldDoToTheProjects() = runTest {
        val kept = Project(ProjectId("kept"), SpaceId("a"), "Thesis")
        val twin = Project(ProjectId("twin"), SpaceId("b"), "THESIS")
        val alone = Project(ProjectId("alone"), SpaceId("b"), "Exams")
        val elsewhere = Project(ProjectId("other"), SpaceId("c"), "Thesis")
        val state = model(FakeSpaceConflictRepository(listOf(uni)), listOf(kept, twin, alone, elsewhere)).uiState.value
        assertEquals(listOf(ProjectMove(twin, kept), ProjectMove(alone, null)), state.moves)
    }

    @Test fun nothingToAskWithoutConflicts() = runTest {
        assertNull(model(FakeSpaceConflictRepository()).uiState.value.conflict)
    }

    @Test fun mergingSaysWhereItWent() = runTest {
        val repository = FakeSpaceConflictRepository(listOf(uni))
        val model = model(repository)
        model.onAction(SpaceConflictAction.Merge(uni))
        runCurrent()
        assertEquals(listOf(uni), repository.merged)
        assertNull(model.uiState.value.conflict)
        assertEquals("Merged into “Uni”", messages.current.value?.text)
    }

    @Test fun aMergeThatCouldNotBeDoneIsSaid() = runTest {
        val repository = FakeSpaceConflictRepository(listOf(uni)).apply { canMerge = false }
        val model = model(repository)
        model.onAction(SpaceConflictAction.Merge(uni))
        runCurrent()
        assertEquals("Those spaces couldn't be merged", messages.current.value?.text)
    }
}
