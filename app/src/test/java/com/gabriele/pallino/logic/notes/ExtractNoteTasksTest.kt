package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.ai.*
import com.gabriele.pallino.data.settings.AppSettings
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
        var today: LocalDate? = null
        var zone: ZoneId? = null
        override suspend fun extractTasks(engine: AiEngine, text: String, today: LocalDate, zone: ZoneId): AiExtraction {
            calls++; this.engine = engine; this.today = today; this.zone = zone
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

    @Test fun errorsNeverSilentlyFallBackToRules() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val ai = Provider(AiExtraction.ModelMissing)
        val extract = ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock)
        assertEquals(NoteExtraction.Problem(AiExtraction.ModelMissing), extract(note, emptyList()))
        assertTrue(extract(note, emptyList(), rules = true) is NoteExtraction.Ready)
        assertEquals(1, ai.calls)
    }
}
