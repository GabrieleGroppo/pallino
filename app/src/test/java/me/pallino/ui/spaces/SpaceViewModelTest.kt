package me.pallino.ui.spaces

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.PALETTE_COUNT
import me.pallino.data.spaces.MAX_SPACES
import me.pallino.data.sharing.FakeSharingRepository
import me.pallino.data.sharing.SharingRefusal
import me.pallino.data.sharing.SpaceMember
import me.pallino.data.sharing.SpaceRole
import me.pallino.data.sharing.SpaceSharing
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaceViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private class Repositories {
        val tasks = FakeTaskRepository(listOf(
            Task(tid(1), UNIVERSITY, "Read thesis", who = "Anna"), Task(tid(2), UNIVERSITY, "Print thesis", done = true),
            Task(tid(3), PERSONAL, "Call Luca"),
        ))
        val notes = FakeNoteRepository(listOf(Note(NoteId("a"), UNIVERSITY, "Thesis", "", projectId = ProjectId("p"))))
        val spaces = FakeSpaceRepository(listOf(
            Space("University", palette = 0, people = listOf(Person("Anna")), id = UNIVERSITY), Space("Personal", palette = 1, id = PERSONAL),
        ))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("p"), UNIVERSITY, "Thesis")))
        val trash = FakeTrashRepository()
    }

    private lateinit var messages: Messages

    private fun TestScope.model(r: Repositories, space: SpaceId, sharing: FakeSharingRepository? = null): SpaceViewModel {
        messages = Messages(backgroundScope)
        val model = SpaceViewModel(space, r.tasks, r.notes, r.spaces, r.projects, r.trash, messages, backgroundScope, sharing)
        models.put("space", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun showsWhatTheSpaceHolds() = runTest {
        val state = model(Repositories(), UNIVERSITY).uiState.value
        assertEquals("University", state.space?.name)
        assertEquals(1, state.openTasks)
        assertEquals(1, state.notes)
        assertFalse(state.isEmpty)
        assertEquals(mapOf("Anna" to 1), state.openByPerson)
        assertEquals(ProjectRow(Project(ProjectId("p"), UNIVERSITY, "Thesis"), openTasks = 0, notes = 1), state.projects.single())
        assertEquals(listOf(tid(1)), state.top.map { it.task.id })
        assertTrue(state.nameTaken("personal"))
        assertTrue(state.projectTaken("thesis"))
        assertFalse(state.projectTaken("thesis", except = ProjectId("p")))
    }

    @Test fun aNameInUseIsRefusedAndTheSavedOneComesBack() = runTest {
        val r = Repositories()
        val model = model(r, UNIVERSITY)
        assertEquals("University", model.rename("Personal"))
        assertEquals("“Personal” is already a space", messages.current.value?.text)
        assertEquals("Studies", model.rename("Studies"))
        runCurrent()
        assertEquals("Studies", model.uiState.value.space?.name)
    }

    @Test fun colourPromptProjectsAndPeopleAreSaved() = runTest {
        val r = Repositories()
        val model = model(r, UNIVERSITY)
        model.onAction(SpaceAction.PaletteChanged(4))
        runCurrent()
        model.onAction(SpaceAction.PromptChanged("Exams first"))
        model.onAction(SpaceAction.ProjectAdded("Exams"))
        runCurrent()
        assertEquals(4, model.uiState.value.space?.palette)
        assertEquals("Exams first", model.uiState.value.space?.prompt)
        assertEquals(listOf("Thesis", "Exams"), model.uiState.value.projects.map { it.project.name })
        model.onAction(SpaceAction.ProjectAdded("exams"))
        runCurrent()
        assertEquals("“exams” is already a project here", messages.current.value?.text)
        assertFalse(model.addPerson("anna"))
        assertTrue(model.addPerson("Marco"))
        model.onAction(SpaceAction.PersonRemoved("Anna"))
        runCurrent()
        assertEquals(listOf("Marco"), model.uiState.value.space?.people?.map { it.name })
        // its Undo puts Anna back where she was
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertEquals(listOf("Anna", "Marco"), model.uiState.value.space?.people?.map { it.name })
    }

    @Test fun twoSpacesCantLookTheSame() = runTest {
        val r = Repositories()
        val model = model(r, UNIVERSITY)
        assertEquals("Personal", model.uiState.value.paletteUsedBy(1)?.name)
        assertNull(model.uiState.value.paletteUsedBy(0)) // its own
        model.onAction(SpaceAction.PaletteChanged(1))
        runCurrent()
        assertEquals(0, model.uiState.value.space?.palette)
        assertEquals("Personal has this one", messages.current.value?.text)
    }

    @Test fun evenAfterALargeRestoreAColourIsNeverShared() {
        val all = List(PALETTE_COUNT) { Space("Space $it", palette = it) }
        val mine = Space("Mine", palette = 0)
        assertEquals("Space 3", SpaceUiState(space = mine, spaces = all + mine).paletteUsedBy(3)?.name)
        assertEquals("Space 3", SpaceUiState(space = mine, spaces = all.drop(1) + mine).paletteUsedBy(3)?.name)
    }

    @Test fun aNewSpaceIsADraftUntilCreated() = runTest {
        val r = Repositories()
        val model = model(r, NEW_SPACE)
        val draft = model.uiState.value.space!!
        assertTrue(model.uiState.value.isNew)
        assertEquals(2, draft.palette) // the first colour no space has
        model.onAction(SpaceAction.PromptChanged("Clients first"))
        runCurrent()
        assertEquals(2, r.spaces.spaces.value.size)
        assertNull(model.create(" "))
        assertEquals("Give the space a name first", messages.current.value?.text)
        assertNull(model.create("university"))
        assertEquals("“university” is already a space", messages.current.value?.text)
        val id = model.create("Work")!!
        val work = r.spaces.spaces.value.single { it.id == id }
        assertEquals(Space("Work", 2, "Clients first", id = id), work)
        assertEquals("Work created", messages.current.value?.text)
    }

    @Test fun aSixthSpaceIsNotMade() = runTest {
        val r = Repositories()
        (3..MAX_SPACES).forEach { r.spaces.add("Space $it", 0) }
        val model = model(r, NEW_SPACE)
        assertNull(model.create("Sixth"))
        assertEquals(SPACES_FULL, messages.current.value?.text)
        assertEquals(MAX_SPACES, r.spaces.spaces.value.size)
    }

    @Test fun deletingMovesWhatIsInItAndCanBeUndone() = runTest {
        val r = Repositories()
        val model = model(r, UNIVERSITY)
        assertTrue(model.delete(PERSONAL))
        assertEquals(listOf(PERSONAL), r.spaces.spaces.value.map { it.id })
        assertEquals("University deleted, everything moved to Personal", messages.current.value?.text)
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertEquals(listOf(1L), r.trash.restored)
    }

    @Test fun aFullSpaceSaysSoAndMakesNoProject() = runTest {
        val r = Repositories()
        r.projects.projects.value = (1..me.pallino.data.projects.MAX_PROJECTS).map { Project(ProjectId("p$it"), UNIVERSITY, "Project $it") }
        val model = model(r, UNIVERSITY)
        assertFalse(model.uiState.value.canAddProject)
        model.onAction(SpaceAction.ProjectAdded("One more"))
        runCurrent()
        assertEquals(10, r.projects.projects.value.size)
        assertEquals(PROJECTS_FULL, messages.current.value?.text)
    }

    @Test fun aSpaceFullOfPeopleSaysSoNotThatTheNameIsTaken() = runTest {
        val r = Repositories()
        val everyone = (1..me.pallino.data.spaces.MAX_PEOPLE).map { Person("Person $it") }
        r.spaces.spaces.value = r.spaces.spaces.value.map { if (it.id == UNIVERSITY) it.copy(people = everyone) else it }
        val model = model(r, UNIVERSITY)
        assertFalse(model.uiState.value.canAddPerson)
        assertFalse(model.addPerson("One more"))
        assertEquals(PEOPLE_FULL, messages.current.value?.text)
    }

    private val shared = SpaceSharing(SpaceRole.Member, "m2", "ada", listOf(SpaceMember("m1", "Ada", SpaceRole.Owner), SpaceMember("m2", "Anna", SpaceRole.Member)))

    @Test fun aSpaceSharedWithThisAccountIsAMembersAndCanBeLeft() = runTest {
        val sharing = FakeSharingRepository().apply { spaces.value = mapOf(UNIVERSITY to shared) }
        val model = model(Repositories(), UNIVERSITY, sharing)
        val state = model.uiState.value
        assertTrue(state.sharingAvailable)
        assertTrue(state.isMember)
        assertEquals(2, state.sharing?.members?.size)
        assertTrue(model.leave())
        assertEquals("leave $UNIVERSITY", sharing.calls.last())
        assertEquals("You left University", messages.current.value?.text)
    }

    @Test fun theOwnerInvitesAndAMemberIsToldItCant() = runTest {
        val sharing = FakeSharingRepository().apply { spaces.value = mapOf(UNIVERSITY to shared.copy(role = SpaceRole.Owner, membershipId = "m1")) }
        val model = model(Repositories(), UNIVERSITY, sharing)
        assertTrue(!model.uiState.value.isMember)
        assertTrue(model.invite()!!.link.contains("/invite#"))
        sharing.refusal = SharingRefusal.NotOwner
        assertNull(model.invite())
        assertEquals("Only the owner of the space can do this", messages.current.value?.text)
    }

    @Test fun withoutSharingTheSpaceIsOnlyHere() = runTest {
        val state = model(Repositories(), UNIVERSITY, FakeSharingRepository(available = false)).uiState.value
        assertTrue(!state.sharingAvailable)
        assertNull(state.sharing)
        assertTrue(!state.isMember)
    }
}
