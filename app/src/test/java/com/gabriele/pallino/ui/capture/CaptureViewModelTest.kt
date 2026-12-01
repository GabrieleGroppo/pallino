package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.logic.tagsIn
import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.projects.MAX_PROJECTS
import com.gabriele.pallino.ui.common.Messages
import com.gabriele.pallino.ui.spaces.PEOPLE_FULL
import com.gabriele.pallino.ui.spaces.PROJECTS_FULL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureViewModelTest {
    private val models = ViewModelStore()
    private val space = SpaceId("uni")
    private val tasks = FakeTaskRepository()
    private val projects = FakeProjectRepository((1..MAX_PROJECTS).map { Project(ProjectId("p$it"), space, "Project $it") })
    @Before fun setMain() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private fun TestScope.model(tasks: com.gabriele.pallino.data.tasks.TaskRepository = this@CaptureViewModelTest.tasks): Pair<CaptureViewModel, Messages> {
        val messages = Messages(backgroundScope)
        val model = CaptureViewModel(tasks, FakeNoteRepository(), FakeSpaceRepository(listOf(Space("Uni", 0, id = space))), projects, FakePlaceRepository(), FakeSettingsRepository(), messages)
        models.put("capture", model)
        return model to messages
    }

    @Test fun aTaskForANewProjectInAFullSpaceIsSavedWithoutOne() = runTest {
        val (model, messages) = model()
        model.onAction(CaptureAction.TaskWritten(Task(TaskId("t"), space, "Read"), "Another"))
        runCurrent()
        assertNull(tasks.tasks.value.single().projectId)
        assertEquals(MAX_PROJECTS, projects.projects.value.size)
        assertEquals("$PROJECTS_FULL. Saved without a project", messages.current.value?.text)
    }

    @Test fun aTaskForAProjectTheSpaceHasGoesInIt() = runTest {
        val (model, messages) = model()
        model.onAction(CaptureAction.TaskWritten(Task(TaskId("t"), space, "Read"), "Project1"))
        runCurrent()
        assertEquals(ProjectId("p1"), tasks.tasks.value.single().projectId)
        assertNull(messages.current.value)
    }

    @Test fun aTaskForSomeoneNewInAFullSpaceSaysItIsForNobody() = runTest {
        // what the data layer does when the space has no room for them
        val fullSpace = object : com.gabriele.pallino.data.tasks.TaskRepository by tasks {
            override suspend fun add(task: Task) = tasks.add(task.copy(who = ""))
        }
        val (model, messages) = model(fullSpace)
        model.onAction(CaptureAction.TaskWritten(Task(TaskId("t"), space, "Read", who = "Stranger"), null))
        runCurrent()
        assertEquals("", tasks.tasks.value.single().who)
        assertEquals("$PEOPLE_FULL. Saved for nobody", messages.current.value?.text)
    }

    @Test fun theTagsOfferedAreTheSpacesMostUsedFirst() {
        val other = SpaceId("other")
        val tasks = listOf(
            Task(TaskId("1"), space, "Read", tags = listOf("a", "B")),
            Task(TaskId("2"), space, "Write", tags = listOf("b")),
            Task(TaskId("3"), space, "Print", tags = listOf("c")),
            Task(TaskId("4"), other, "Elsewhere", tags = listOf("q")),
        )
        val notes = listOf(
            Note(NoteId("n"), space, "Plan", "#b", tags = listOf("b")),
            Note(NoteId("t"), space, "Template", "#z", tags = listOf("z"), type = NoteType.Template),
        )
        // as first written; then as often as they are used
        assertEquals(listOf("B", "a", "c"), tagsIn(space, tasks, notes))
    }
}
