package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.ai.*
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import java.time.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ExtractNoteTasksTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-02T23:30:00Z"), ZoneId.of("Europe/Rome"))
    private val note = Note(NoteId("note"), PERSONAL, "Plans", "- [ ] Call Luca tomorrow\n  - [ ] Ask about the report", projectId = ProjectId("project"))

    private class Provider(var result: AiExtraction) : AiProvider {
        var calls = 0
        var engine: AiEngine? = null
        var request: TaskExtractionRequest? = null
        val today get() = request?.now?.toLocalDate()
        val zone get() = request?.zone
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
            calls++; this.engine = engine; this.request = request
            return result
        }
    }

    @Test fun rulesAreDefaultAndUseTheInjectedClock() = runTest {
        val settings = FakeSettingsRepository()
        val ai = Provider(AiExtraction.Failed)
        val proposals = (ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(note, emptyList()) as NoteExtraction.Ready).proposals
        assertEquals(0, ai.calls)
        assertEquals(LocalDate.of(2026, 11, 4), proposals[0].task.day)
        assertEquals(0, proposals[1].parent)
    }

    @Test fun selectedModelGetsCurrentDateAndZoneAndProposalsGetNoteScope() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai, localModel = LocalModel.Qwen3Small) }
        val ai = Provider(AiExtraction.Success(listOf(AiTask("Call Luca", evidence = "Call Luca tomorrow"), AiTask("Ask about report", parent = 0, evidence = "Ask about the report"))))
        val result = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(note, emptyList()) as NoteExtraction.Ready
        assertEquals(AiEngine.OnDevice(LocalModel.Qwen3Small), ai.engine)
        assertEquals(LocalDate.of(2026, 11, 3), ai.today)
        assertEquals(clock.zone, ai.zone)
        assertEquals(0, result.proposals[1].parent)
        result.proposals.forEach { assertEquals(note.space, it.task.space); assertEquals(note.id, it.task.noteId); assertEquals(note.projectId, it.task.projectId) }
    }

    @Test fun deduplicatesLinkedTasksAndRemapsSurvivingParents() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val existing = FakeTaskRepository(listOf(Task(TaskId.new(), note.space, "Call Luca", noteId = note.id)))
        val ai = Provider(AiExtraction.Success(listOf(
            AiTask("Call Luca", evidence = "Call Luca tomorrow"), AiTask("New parent", evidence = "Call Luca tomorrow"),
            AiTask("New child", parent = 1, evidence = "Ask about the report"), AiTask(" new child ", evidence = "Ask about the report"),
        )))
        val result = ExtractNoteTasks(settings, existing, ai, clock)(note, emptyList()) as NoteExtraction.Ready
        assertEquals(listOf("New parent", "New child"), result.proposals.map { it.task.title })
        assertEquals(0, result.proposals[1].parent)
    }

    @Test fun whatTheAiFindsUnderATaskTheNoteAlreadyHasGoesUnderIt() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val gift = Task(TaskId.new(), note.space, "Comprare il regalo", noteId = note.id)
        val done = Task(TaskId.new(), note.space, "Pagare", noteId = note.id, done = true)
        val existing = FakeTaskRepository(listOf(gift, done, Task(TaskId.new(), note.space, "Incartarlo", noteId = note.id, parentId = gift.id)))
        val ai = Provider(AiExtraction.Success(listOf(
            AiTask("comprare il regalo ", evidence = "Call Luca tomorrow"), AiTask("Incartarlo", parent = 0, evidence = "Call Luca tomorrow"),
            AiTask("Scrivere il biglietto", parent = 0, evidence = "Ask about the report"),
            AiTask("Pagare", evidence = "Call Luca tomorrow"), AiTask("Chiedere lo scontrino", parent = 3, evidence = "Ask about the report"),
        )))
        val result = ExtractNoteTasks(settings, existing, ai, clock)(note, emptyList()) as NoteExtraction.Ready
        assertEquals(listOf("Scrivere il biglietto", "Chiedere lo scontrino"), result.proposals.map { it.task.title })
        assertEquals(gift, result.proposals[0].under)
        assertNull(result.proposals[0].parent)
        // a done task gets nothing new under it: what was under it is a task of its own
        assertFalse(result.proposals[1].isSubtask)
    }

    @Test fun extractingAgainLeavesWhatTheNoteStillSaysAndProposesWhatChanged() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val text = "Sabato devo comprare il regalo. Poi devo incartarlo. Ogni giorno alle 9 prendere la medicina."
        val edited = note.copy(body = text, tags = listOf("casa"))
        val gift = Task(TaskId.new(), note.space, "Comprare il regalo", day = LocalDate.of(2026, 11, 7), noteId = note.id, source = "Sabato devo comprare il regalo.")
        val wrap = Task(TaskId.new(), note.space, "Incartare il regalo", noteId = note.id, parentId = gift.id, source = "Poi devo incartarlo.")
        val pill = Task(TaskId.new(), note.space, "Prendere la medicina", day = LocalDate.of(2026, 11, 2), time = "8:00 AM", noteId = note.id,
            recurrence = Recurrence(RepeatUnit.Day), source = "Ogni giorno alle 8 prendere la medicina.")
        val ai = Provider(AiExtraction.Success(listOf(
            // a week later "sabato" is another day, and this time the AI calls the second one otherwise
            AiTask("Comprare il regalo", day = LocalDate.of(2026, 11, 14), evidence = "Sabato devo comprare il regalo."),
            AiTask("Incartarlo", parent = 0, evidence = "Poi devo incartarlo."),
            AiTask("Prendere la medicina", time = LocalTime.of(9, 0), recurrence = Recurrence(RepeatUnit.Day), evidence = "Ogni giorno alle 9 prendere la medicina."),
        )))
        val result = ExtractNoteTasks(settings, FakeTaskRepository(listOf(gift, wrap, pill)), ai, clock)(edited, emptyList()) as NoteExtraction.Ready
        val change = result.proposals.single()
        assertEquals(pill, change.replaces)
        // the time the note now says; the day stays, and the note's tags aren't added to a task that has its own
        assertEquals(pill.copy(time = "9:00 AM", source = "Ogni giorno alle 9 prendere la medicina."), change.task)
        assertFalse(change.isSubtask)
    }

    @Test fun aNewTaskKeepsTheWordsItWasFoundIn() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val ai = Provider(AiExtraction.Success(listOf(AiTask("Call Luca", evidence = "Call Luca tomorrow"))))
        val result = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(note, emptyList()) as NoteExtraction.Ready
        assertEquals("Call Luca tomorrow", result.proposals.single().task.source)
        // with the rules, the line as written
        val rules = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(note, emptyList(), rules = true) as NoteExtraction.Ready
        assertEquals(listOf("- [ ] Call Luca tomorrow", "- [ ] Ask about the report"), rules.proposals.map { it.task.source })
    }

    @Test fun checksUnambiguousRelativeDatesAgainstTheSameClockGivenToAi() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val ai = Provider(AiExtraction.Success(listOf(
            AiTask("Chiamare Luca", day = LocalDate.of(2026, 11, 3), evidence = "Devo chiamare Luca domani"),
            AiTask("Send report", day = LocalDate.of(2026, 11, 3), deadline = LocalDate.of(2026, 11, 3), evidence = "I must send the report by tomorrow"),
        )))
        val extract = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)
        val result = extract(note, emptyList()) as NoteExtraction.Ready
        assertEquals(LocalDate.of(2026, 11, 4), result.proposals[0].task.day)
        assertNull(result.proposals[1].task.day)
        assertEquals(LocalDate.of(2026, 11, 4), result.proposals[1].task.deadline)
    }

    @Test fun aStepDelegatedToTheCloudAsksForTheCloudEngine() = runTest {
        val settings = FakeSettingsRepository().apply {
            this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai, localModel = LocalModel.Qwen3Small, cloudAiSteps = setOf(AiStep.TaskExtraction))
        }
        val ai = Provider(AiExtraction.KeyMissing)
        val extract = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)
        assertEquals(NoteExtraction.Problem(AiExtraction.KeyMissing), extract(note, emptyList()))
        assertEquals(AiEngine.Cloud, ai.engine)
        settings.settings.value = settings.settings.value.copy(cloudAiSteps = emptySet())
        extract(note, emptyList())
        assertEquals(AiEngine.OnDevice(LocalModel.Qwen3Small), ai.engine)
    }

    @Test fun everyFieldTheCloudFindsGoesInTheProposalAsTheAppWouldWriteIt() = runTest {
        val settings = FakeSettingsRepository().apply {
            this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai, cloudAiSteps = setOf(AiStep.TaskExtraction))
        }
        val spaces = FakeSpaceRepository(listOf(Space("Personal", people = listOf(Person("Marco Bianchi")), id = note.space)))
        val ai = Provider(AiExtraction.Success(listOf(
            AiTask(
                // no date word in the quote: nothing for the parser to check, so the time alone decides the day
                "Call Luca", evidence = "Ask about the report", description = "About the report", time = LocalTime.of(15, 0),
                priority = 1, tags = listOf("work", "calls", "q4", "extra"), assignee = "Marco Bianchi", location = "Office",
                reminders = listOf(Reminder.Before(30)), deadlineTime = LocalTime.of(17, 0),
            ),
            AiTask("Gym", evidence = "Ask about the report", recurrence = Recurrence(RepeatUnit.Week)),
        )))
        val result = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock, spaces)(note, listOf("Office")) as NoteExtraction.Ready
        assertEquals(listOf("Marco Bianchi"), ai.request!!.people)
        assertEquals(listOf("Office"), ai.request!!.places)
        assertEquals(LocalTime.of(21, 0), ai.request!!.evening)
        assertEquals(note.title + "\n" + note.body, ai.request!!.text)
        val call = result.proposals[0].task
        assertEquals("About the report", call.desc)
        // a time alone is today, written as the app writes times; no deadline, so no deadline time
        assertEquals(LocalDate.of(2026, 11, 3), call.day)
        assertEquals("3:00 PM", call.time)
        assertEquals("", call.deadlineTime)
        assertEquals(1, call.prio)
        assertEquals(listOf("work", "calls", "q4"), call.tags)
        assertEquals("Marco Bianchi", call.who)
        assertEquals("Office", call.location)
        assertEquals(listOf<Reminder>(Reminder.Before(30)), call.reminders)
        // a repeat starts on its first day
        val gym = result.proposals[1].task
        assertEquals(Recurrence(RepeatUnit.Week), gym.recurrence)
        assertEquals(LocalDate.of(2026, 11, 3), gym.day)
        assertEquals(4, gym.prio)
        assertEquals("", gym.who)
    }

    @Test fun aNotesTasksCarryItsTagsAfterTheirOwnWithRulesAndWithAi() = runTest {
        val tagged = note.copy(tags = listOf("work", "q4"))
        val settings = FakeSettingsRepository()
        val rules = ExtractNoteTasks(settings, FakeTaskRepository(), null, clock)(tagged, emptyList()) as NoteExtraction.Ready
        rules.proposals.forEach { assertEquals(listOf("work", "q4"), it.task.tags) }
        settings.settings.value = AppSettings(extractionMode = ExtractionMode.Ai)
        val ai = Provider(AiExtraction.Success(listOf(AiTask("Call Luca", evidence = "Call Luca", tags = listOf("calls", "work")))))
        val result = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(tagged, emptyList()) as NoteExtraction.Ready
        // three at most, no repeats
        assertEquals(listOf("calls", "work", "q4"), result.proposals.single().task.tags)
    }

    @Test fun errorsNeverSilentlyFallBackToRules() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val ai = Provider(AiExtraction.ModelMissing)
        val extract = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)
        assertEquals(NoteExtraction.Problem(AiExtraction.ModelMissing), extract(note, emptyList()))
        assertTrue(extract(note, emptyList(), rules = true) is NoteExtraction.Ready)
        assertEquals(1, ai.calls)
    }

    @Test fun aBookmarkGivesTasksOnlyFromItsNotes() = runTest {
        val site = BookmarkPreview("https://example.org/show", "Book your tickets by friday", "Book your tickets by friday!")
        val bookmark = Note(NoteId("b"), PERSONAL, site.title, BookmarkMarkdown.write(site, "- [ ] Ask Anna tomorrow"), type = NoteType.Bookmark)
        // the rules: the to-do, not the site's title or description
        val rules = ExtractNoteTasks(FakeSettingsRepository(), FakeTaskRepository(), Provider(AiExtraction.Failed), clock)
        val proposals = (rules(bookmark, emptyList()) as NoteExtraction.Ready).proposals
        assertEquals(listOf("Ask Anna"), proposals.map { it.task.title })
        assertEquals("- [ ] Ask Anna tomorrow", proposals.single().task.source)
        // the AI reads the notes alone, with a title the user wrote
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val ai = Provider(AiExtraction.Success(emptyList()))
        ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(bookmark, emptyList())
        assertEquals("- [ ] Ask Anna tomorrow", ai.request?.text)
        ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(bookmark.copy(title = "Show"), emptyList())
        assertEquals("Show\n- [ ] Ask Anna tomorrow", ai.request?.text)
        // a bookmark with no notes has nothing to ask
        val calls = ai.calls
        assertEquals(NoteExtraction.Ready(emptyList()), ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)(bookmark.copy(body = BookmarkMarkdown.write(site)), emptyList()))
        assertEquals(calls, ai.calls)
    }
}
