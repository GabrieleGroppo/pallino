package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingAiProviderTest {
    private class Engine(val result: AiExtraction) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, text: String, today: LocalDate, zone: ZoneId): AiExtraction {
            asked += engine
            return result
        }
    }

    private val today = LocalDate.of(2026, 11, 2)
    private val zone = ZoneId.of("Europe/Rome")
    private val onPhone = AiEngine.OnDevice(LocalModel.Qwen3Small)

    @Test fun eachStepGoesOnlyToTheEngineAskedFor() = runTest {
        val local = Engine(AiExtraction.Success(emptyList()))
        val cloud = Engine(AiExtraction.KeyMissing)
        val ai = RoutingAiProvider(local, cloud)
        assertEquals(AiExtraction.Success(emptyList()), ai.extractTasks(onPhone, "note", today, zone))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertTrue(cloud.asked.isEmpty())
        // a cloud failure stays a failure: the note isn't moved to the phone, nor the other way round
        assertEquals(AiExtraction.KeyMissing, ai.extractTasks(AiEngine.Cloud, "note", today, zone))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud), cloud.asked)
    }

    @Test fun aMissingEngineIsUnavailable() = runTest {
        val local = Engine(AiExtraction.Failed)
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(local, cloud = null).extractTasks(AiEngine.Cloud, "note", today, zone))
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(onDevice = null, cloud = local).extractTasks(onPhone, "note", today, zone))
        assertTrue(local.asked.isEmpty())
    }
}
