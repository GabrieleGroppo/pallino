package me.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingAiProviderTest {
    private class Engine(val result: AiExtraction) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
            asked += engine
            return result
        }
    }

    private val note = TaskExtractionRequest("note", LocalDate.of(2026, 11, 2).atTime(9, 0), ZoneId.of("Europe/Rome"))

    @Test fun aFailureOfTheCloudStaysOneAndNothingLooksForTasksOnThePhone() = runTest {
        val photos = Reader("phone")
        val cloud = Engine(AiExtraction.KeyMissing)
        val ai = RoutingAiProvider(photos, mapOf(CloudAi.Google to cloud))
        assertEquals(AiExtraction.KeyMissing, ai.extractTasks(AiEngine.Cloud(CloudAi.Google), note))
        assertEquals(listOf<AiEngine>(AiEngine.Cloud(CloudAi.Google)), cloud.asked)
        assertEquals(AiExtraction.Unavailable, ai.extractTasks(AiEngine.OnDevice, note))
        assertEquals(1, cloud.asked.size)
        // a service there is no engine for
        assertEquals(AiExtraction.Unavailable, ai.extractTasks(AiEngine.Cloud(CloudAi.Mistral), note))
        assertEquals(1, cloud.asked.size)
    }

    /** Reads photos as [name]; counts where it was asked. */
    private class Reader(val name: String) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading = PhotoReading.Read(name).also { asked += engine }
    }

    @Test fun aPhotoGoesToTheCloudOnlyWhenAsked() = runTest {
        val cloud = Reader("cloud")
        val photos = Reader("phone")
        val ai = RoutingAiProvider(photos, mapOf(CloudAi.Google to cloud))
        assertEquals(PhotoReading.Read("phone"), ai.readPhoto(AiEngine.OnDevice, "content://p"))
        assertTrue(cloud.asked.isEmpty())
        assertEquals(PhotoReading.Read("cloud"), ai.readPhoto(AiEngine.Cloud(CloudAi.Google), "content://p"))
        assertEquals(listOf<AiEngine>(AiEngine.OnDevice), photos.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud(CloudAi.Google)), cloud.asked)
        // nothing that reads photos where the step runs
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(photos, cloud = emptyMap()).readPhoto(AiEngine.Cloud(CloudAi.Google), "p"))
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(onDevice = null, cloud = mapOf(CloudAi.Google to cloud)).readPhoto(AiEngine.OnDevice, "p"))
    }

    @Test fun eachServiceOfTheCloudIsAskedOnlyWhenItIsTheOnePicked() = runTest {
        val google = Engine(AiExtraction.RateLimited)
        val mistral = Engine(AiExtraction.Success(emptyList()))
        val ai = RoutingAiProvider(onDevice = null, cloud = mapOf(CloudAi.Google to google, CloudAi.Mistral to mistral))
        assertEquals(AiExtraction.Success(emptyList()), ai.extractTasks(AiEngine.Cloud(CloudAi.Mistral), note))
        assertTrue(google.asked.isEmpty())
        // one over its quota doesn't send the note to the other
        assertEquals(AiExtraction.RateLimited, ai.extractTasks(AiEngine.Cloud(CloudAi.Google), note))
        assertEquals(1, mistral.asked.size)
    }
}
