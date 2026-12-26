package me.pallino.ui.pool

import me.pallino.logic.pool.ReadSpokenTasks
import androidx.lifecycle.SavedStateHandle
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.AiProvider
import me.pallino.data.FakeNoteRepository
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.FakeTodayRepository
import me.pallino.data.FakeTrashRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Person
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
import me.pallino.ui.tasks.TaskCommands
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** A small life in three spaces, on Wednesday 23 December 2026 at 9: what the pool's tests are made with. */
internal class PoolSample(empty: Boolean = false, private val ai: AiProvider? = null) {
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 23, 9, 0)
    val today: LocalDate = now.toLocalDate()
    val clock: Clock = Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
    val home = Space("Personal", 1, id = SpaceId("home"))
    val uni = Space("University", 0, id = SpaceId("uni"))
    val club = Space("Rotaract", 2, id = SpaceId("club"), people = listOf(Person("Luca"), Person("Marta")))
    val thesis = Project(ProjectId("thesis"), uni.id, "Thesis")
    val dinner = Project(ProjectId("dinner"), club.id, "Charity dinner")
    val house = Project(ProjectId("house"), home.id, "house")
    val books = Project(ProjectId("books"), home.id, "books")
    private var n = 0
    private fun task(
        title: String, space: Space, inDays: Long? = null, time: String = "", project: Project? = null, tags: List<String> = emptyList(), prio: Int = 4, who: String = me.pallino.data.ME,
        done: Boolean = false, parent: String? = null,
    ) = Task(
        TaskId("t${n++}"), space.id, title, day = inDays?.let(today::plusDays), time = time, projectId = project?.id, tags = tags, prio = prio, who = who, done = done, parentId = parent?.let(::TaskId),
    )

    val tasks = FakeTaskRepository(if (empty) emptyList() else listOf(
        task("Finish chapter 3", uni, 0, "3:00 PM", thesis, prio = 1), // t0
        task("Pay the electricity bill", home, -1, project = house),
        task("Call the plumber about the boiler", home, 0, "11:30 AM", house),
        task("Book the hall", club, 1, project = dinner, who = "Luca"),
        task("Send the invitations", club, 1, "6:00 PM", dinner, prio = 2),
        task("Buy the last presents", home, 1, tags = listOf("xmas")), // t5, with a tag of before
        task("Print the poster", uni, 6, project = thesis),
        task("Dentist", home, 20, "9:30 AM"),
        task("Learn to make fresh pasta", home),
        task("Read Ginzburg", home, project = books),
        task("Choose the sources", uni, project = thesis, done = true), // t10
        task("Check the figures", uni, parent = "t0", project = thesis),
        task("Rewrite the opening", uni, parent = "t0", project = thesis, done = true),
    ))
    private fun at(daysAgo: Long) = now.minusDays(daysAgo).toInstant(ZoneOffset.UTC)
    val notes = FakeNoteRepository(if (empty) emptyList() else listOf(
        Note(NoteId("n1"), uni.id, "Thesis", "The advisor wants chapter 3 before Christmas, with the new figures.\n\nThe tables go in the appendix.", projectId = thesis.id, createdAt = at(0)),
        Note(NoteId("n2"), uni.id, "Sources", "Ginzburg, Levi, Calvino.\n\n- [x] Levi\n- [ ] Calvino", projectId = thesis.id, createdAt = at(1)),
        Note(NoteId("n3"), home.id, "Boiler", "The plumber's number is on the boiler itself.", createdAt = at(40)),
    ))
    val spaces = FakeSpaceRepository(if (empty) listOf(home) else listOf(home, uni, club))
    val projects = FakeProjectRepository(if (empty) emptyList() else listOf(thesis, dinner, house, books))
    val settings = FakeSettingsRepository().apply {
        capturePreferences.value = capturePreferences.value.copy(currentSpace = home.id, firstName = "Ada")
        tasksPreferences.value = tasksPreferences.value.copy(initials = "AL")
        if (ai != null) settings.value = settings.value.copy(aiMode = AiMode.Cloud)
    }
    val trash = FakeTrashRepository()
    val saved = SavedStateHandle()

    val celebrations = Celebrations(clock)

    fun model(scope: CoroutineScope, messages: Messages, dispatcher: CoroutineDispatcher = Dispatchers.Default) = PoolViewModel(
        tasks, notes, spaces, projects, settings, FakeTodayRepository(today, now), trash, messages,
        TaskCommands(tasks, messages, clock, celebrations), ReadSpokenTasks(settings, ai, clock), scope, saved, clock, dispatcher,
    )

    fun notesModel(messages: Messages, dispatcher: CoroutineDispatcher = Dispatchers.Default) = PoolNotesViewModel(notes, projects, settings, FakeTodayRepository(today, now), messages, ZoneOffset.UTC, dispatcher)

    fun task(title: String): Task = tasks.tasks.value.single { it.title == title }
}
