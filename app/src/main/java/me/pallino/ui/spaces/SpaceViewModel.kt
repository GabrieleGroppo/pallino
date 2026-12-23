package me.pallino.ui.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.Note
import me.pallino.data.PALETTE_COUNT
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.sameProjectName
import me.pallino.data.sameSpaceName
import me.pallino.data.spaces.AddSpaceResult
import me.pallino.data.projects.AddProjectResult
import me.pallino.data.qualifiedProjectName
import me.pallino.data.projects.MAX_PROJECTS
import me.pallino.data.spaces.MAX_PEOPLE
import me.pallino.data.spaces.MAX_SPACES
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.logic.Ranked
import me.pallino.logic.focusContextOf
import me.pallino.logic.rankAll
import me.pallino.logic.spaces.ProjectMove
import me.pallino.logic.spaces.projectMoves
import me.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import me.pallino.data.sharing.Invitation
import me.pallino.data.sharing.SharingRepository
import me.pallino.data.sharing.SharingResult
import me.pallino.data.sharing.SpaceMember
import me.pallino.data.sharing.SpaceSharing
import me.pallino.ui.sharing.problem
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The page of a space not made yet: a draft until Create. */
val NEW_SPACE = SpaceId("new")

/** Said when a space can't be made: there are already [MAX_SPACES]. */
const val SPACES_FULL = "Up to $MAX_SPACES spaces: delete one to make a new one"

/** Said when a project can't be made: the space already has [MAX_PROJECTS]. */
const val PROJECTS_FULL = "Up to $MAX_PROJECTS projects in a space: delete one to make a new one"

/** Said when a person can't be added: the space already has [MAX_PEOPLE]. */
const val PEOPLE_FULL = "Up to $MAX_PEOPLE people in a space: remove one to add another"

/** A project of the space, with what it holds. */
data class ProjectRow(val project: Project, val openTasks: Int, val notes: Int)

data class SpaceUiState(
    val isLoading: Boolean = true,
    /** The space (a draft for a new one); null once it is gone. */
    val space: Space? = null,
    val isNew: Boolean = false,
    val spaces: List<Space> = emptyList(),
    val projects: List<ProjectRow> = emptyList(),
    /** Those of every space: what is in this one meets them if it moves. */
    val allProjects: List<Project> = emptyList(),
    val openTasks: Int = 0,
    val notes: Int = 0,
    /** No task (done or not) and no note: deleting it takes only its projects. */
    val isEmpty: Boolean = true,
    /** Open tasks per person of the space. */
    val openByPerson: Map<String, Int> = emptyMap(),
    /** The first three of Focus in this space. */
    val top: List<Ranked> = emptyList(),
    /** Signed in to a server that shares spaces: the space can have members. */
    val sharingAvailable: Boolean = false,
    /** How the account shares it, as the last sync said; null while it is only on this phone. */
    val sharing: SpaceSharing? = null,
) {
    /** Another account's space, shared with this one: its name, colour and prompt are the owner's, and it is left, not deleted. */
    val isMember: Boolean get() = sharing?.isOwner == false

    /** What becomes of this space's projects if what is in it goes to [to]. */
    fun movesTo(to: SpaceId): List<ProjectMove> = projectMoves(allProjects, space?.id ?: NEW_SPACE, to)

    /** Under [MAX_PROJECTS]: a new project can be made here. */
    val canAddProject: Boolean get() = projects.size < MAX_PROJECTS

    /** Under [MAX_PEOPLE]: a new person can be added here. */
    val canAddPerson: Boolean get() = (space?.people?.size ?: 0) < MAX_PEOPLE

    /** Another space has this name. */
    fun nameTaken(name: String): Boolean = spaces.any { it.id != space?.id && sameSpaceName(it.name, name) }

    /** The other space with this colour and its shape, by which the two would be taken for one; none once every one is in use. */
    fun paletteUsedBy(palette: Int): Space? {
        val others = spaces.filter { it.id != space?.id }
        return if (others.distinctBy { it.palette }.size >= PALETTE_COUNT) null else others.firstOrNull { it.palette == palette }
    }

    /** Another project of the space has this name ("Charity dinner" and "charity-dinner" are the same). */
    fun projectTaken(name: String, except: ProjectId? = null): Boolean =
        name.isNotBlank() && projects.any { it.project.id != except && sameProjectName(it.project.name, name) }
}

sealed interface SpaceAction {
    /** The name as it is when editing ends: saved unless another space has it. */
    data class Renamed(val name: String) : SpaceAction
    data class PaletteChanged(val palette: Int) : SpaceAction
    data class PromptChanged(val prompt: String) : SpaceAction
    /** Takes a person out, with Undo; their tasks stay, for nobody. */
    data class PersonRemoved(val name: String) : SpaceAction
    data class ProjectAdded(val name: String) : SpaceAction
    data class ProjectRenamed(val id: ProjectId, val name: String) : SpaceAction
    /** The project's icon, by its key ([me.pallino.logic.projects.ProjectIconKeys]); empty for none. */
    data class ProjectIconChanged(val id: ProjectId, val icon: String) : SpaceAction
    /** Into the trash, with Undo. */
    data class ProjectDeleted(val id: ProjectId) : SpaceAction
}

/** A space's page: its name, colour, prompt, projects and people; or, for [NEW_SPACE], the draft of a new one. */
class SpaceViewModel(
    private val spaceId: SpaceId,
    tasks: TaskRepository,
    notes: NoteRepository,
    private val spaces: SpaceRepository,
    private val projects: ProjectRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    /** Sharing spaces between accounts; none in tests that don't need it. */
    private val sharing: SharingRepository? = null,
) : ViewModel() {
    private val isNew = spaceId == NEW_SPACE
    /** The new space's colour and prompt, until Create; its palette is picked once the spaces are known. */
    private val draft = MutableStateFlow<Space?>(null)

    private data class Lists(val tasks: List<Task>, val notes: List<Note>, val spaces: List<Space>, val projects: List<Project>)

    private val lists = combine(tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), projects.observeProjects(), ::Lists)

    private data class Shared(val available: Boolean, val sharing: SpaceSharing?)

    private val shared = if (sharing == null || isNew) flowOf(Shared(false, null))
        else combine(sharing.observeAvailable(), sharing.observeSharing(spaceId), ::Shared)

    val uiState: StateFlow<SpaceUiState> = combine(lists, draft, shared) { l, d, sh ->
        state(l, d).copy(sharingAvailable = sh.available, sharing = sh.sharing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpaceUiState())

    private fun state(l: Lists, d: Space?): SpaceUiState {
        val space = if (isNew) d ?: Space("", firstFreePalette(l.spaces), id = NEW_SPACE) else l.spaces.firstOrNull { it.id == spaceId }
        val inSpace = l.tasks.filter { it.space == spaceId }
        return SpaceUiState(
            isLoading = false, space = space, isNew = isNew, spaces = l.spaces,
            projects = l.projects.filter { it.space == spaceId }.map { p ->
                ProjectRow(p, l.tasks.count { it.projectId == p.id && !it.done }, l.notes.count { it.projectId == p.id })
            },
            allProjects = l.projects,
            openTasks = inSpace.count { !it.done }, notes = l.notes.count { it.space == spaceId },
            isEmpty = inSpace.isEmpty() && l.notes.none { it.space == spaceId },
            openByPerson = inSpace.filter { !it.done && it.who != null }.groupingBy { it.who!! }.eachCount(),
            top = if (isNew) emptyList() else rankAll(inSpace, focusContextOf(l.spaces, l.projects)).take(3),
        )
    }

    /** The first colour no space uses yet. */
    private fun firstFreePalette(all: List<Space>): Int {
        val used = all.map { it.palette }.toSet()
        return (0 until PALETTE_COUNT).firstOrNull { it !in used } ?: (all.size % PALETTE_COUNT)
    }

    private fun current(): Space? = uiState.value.space

    fun onAction(action: SpaceAction) {
        val s = uiState.value
        val space = s.space ?: return
        // what is typed is saved even when the page is being left
        appScope.launch {
            when (action) {
                is SpaceAction.Renamed -> rename(action.name)
                is SpaceAction.PaletteChanged -> when (val other = s.paletteUsedBy(action.palette)) {
                    null -> change(space.copy(palette = action.palette))
                    else -> messages.show("${other.name} has this one")
                }
                is SpaceAction.PromptChanged -> change((current() ?: space).copy(prompt = action.prompt))
                is SpaceAction.PersonRemoved -> spaces.removePerson(spaceId, action.name)?.let { r ->
                    messages.show(
                        if (r.taskIds.isEmpty()) "${action.name} removed" else "${action.name} removed; their tasks are for nobody now", "Undo",
                    ) { spaces.restorePerson(r) }
                }
                is SpaceAction.ProjectAdded -> {
                    val name = action.name.trim()
                    when {
                        name.isEmpty() -> Unit
                        s.projectTaken(name) -> messages.show("“$name” is already a project here")
                        else -> if (projects.add(spaceId, name) is AddProjectResult.Full) messages.show(PROJECTS_FULL)
                    }
                }
                is SpaceAction.ProjectRenamed -> projects.rename(action.id, action.name)
                is SpaceAction.ProjectIconChanged -> projects.setIcon(action.id, action.icon)
                is SpaceAction.ProjectDeleted -> {
                    val named = s.projects.firstOrNull { it.project.id == action.id }?.let { qualifiedProjectName(space.name, it.project.name) }
                    deleted(if (named == null) "Project deleted" else "$named deleted", projects.delete(action.id))
                }
            }
        }
    }

    /** A colour or a prompt: kept in the draft of a new space, saved at once for one that exists. */
    private suspend fun change(space: Space) {
        if (isNew) draft.value = space else spaces.update(space)
    }

    /**
     * Saves [name] as the space's name unless it is empty or another space's (a message says so). Returns the name
     * the space has now, for the field to show.
     */
    suspend fun rename(name: String): String = appScope.async {
        val space = current()
        if (isNew || space == null || name == space.name) return@async name
        if (!spaces.update(space.copy(name = name)) && name.isNotBlank()) messages.show("“${name.trim()}” is already a space")
        spaces.getSpaces().firstOrNull { it.id == spaceId }?.name ?: space.name
    }.await()

    /** Makes the new space with [name] and the colour and prompt chosen; returns it, or null (a message says why). */
    suspend fun create(name: String): SpaceId? {
        val n = name.trim()
        val s = uiState.value
        val draft = s.space ?: return null
        return when {
            n.isEmpty() -> null.also { messages.show("Give the space a name first") }
            s.nameTaken(n) -> null.also { messages.show("“$n” is already a space") }
            else -> appScope.async {
                when (val added = spaces.add(n, draft.palette)) {
                    AddSpaceResult.Full -> null.also { messages.show(SPACES_FULL) }
                    is AddSpaceResult.Added -> added.id.also { id ->
                        if (draft.prompt.isNotBlank()) spaces.update(draft.copy(name = n, id = id))
                        messages.show("$n created")
                    }
                }
            }.await()
        }
    }

    /** Adds a person to the space; false, with a message, if someone there has the name. */
    suspend fun addPerson(name: String): Boolean {
        val room = uiState.value.canAddPerson
        return spaces.addPerson(spaceId, name.trim()).also { if (!it) messages.show(if (room) "“${name.trim()}” is already here" else PEOPLE_FULL) }
    }

    /** Saves a person's new name (their tasks follow) and role; false, with a message, if someone else has the name. */
    suspend fun editPerson(old: String, name: String, role: String): Boolean =
        spaces.editPerson(spaceId, old, name, role).also { if (!it) messages.show("“${name.trim()}” is already here") }

    /** Deletes the space, moving what is in it to [moveTo] (null: with it); true when it went. */
    suspend fun delete(moveTo: SpaceId?): Boolean {
        val s = uiState.value
        val space = s.space ?: return false
        return appScope.async {
            val entry = spaces.delete(spaceId, moveTo) ?: return@async false
            val target = s.spaces.firstOrNull { it.id == moveTo }
            deleted(if (target == null || s.isEmpty) "${space.name} deleted" else "${space.name} deleted, everything moved to ${target.name}", entry)
            true
        }.await()
    }

    /** A new invitation to the space, or null (a message says why). */
    suspend fun invite(): Invitation? {
        val r = sharing?.invite(spaceId) ?: return null
        r.problem()?.let { messages.show(it) }
        return (r as? SharingResult.Done)?.value
    }

    /** Leaves the space (a member): true once out; it then goes from this phone. */
    suspend fun leave(): Boolean = appScope.async {
        val name = uiState.value.space?.name ?: ""
        val r = sharing?.leave(spaceId) ?: return@async false
        r.problem()?.let { messages.show(it) } ?: messages.show("You left $name")
        r is SharingResult.Done
    }.await()

    /** Takes [member] out of the space (the owner). */
    fun removeMember(member: SpaceMember) {
        appScope.launch {
            val r = sharing?.remove(spaceId, member.id) ?: return@launch
            messages.show(r.problem() ?: "${member.name} is no longer in ${uiState.value.space?.name ?: "the space"}")
        }
    }

    private fun deleted(text: String, entry: Long?) {
        if (entry == null) messages.show(text) else messages.show(text, "Undo") { if (trash.restore(entry)) messages.show("Put back") }
    }

    companion object {
        fun factory(container: AppContainer, space: SpaceId) = viewModelFactory {
            initializer {
                SpaceViewModel(
                    space, container.tasks, container.notes, container.spaces, container.projects, container.trash,
                    container.messages, container.appScope, container.sharing,
                )
            }
        }
    }
}
