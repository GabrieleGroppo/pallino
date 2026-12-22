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
    private val onPhone = AiEngine.OnDevice(LocalModel.Qwen3Small)

    @Test fun eachStepGoesOnlyToTheEngineAskedFor() = runTest {
        val local = Engine(AiExtraction.Success(emptyList()))
        val cloud = Engine(AiExtraction.KeyMissing)
        val ai = RoutingAiProvider(local, mapOf(CloudAi.Google to cloud))
        assertEquals(AiExtraction.Success(emptyList()), ai.extractTasks(onPhone, note))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertTrue(cloud.asked.isEmpty())
        // a cloud failure stays a failure: the note isn't moved to the phone, nor the other way round
        assertEquals(AiExtraction.KeyMissing, ai.extractTasks(AiEngine.Cloud(CloudAi.Google), note))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud(CloudAi.Google)), cloud.asked)
    }

    /** Tidies tasks as [name] would; counts where it was asked. */
    private class Tidier(val name: String) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy =
            AiTidy.Success(TaskReading(name)).also { asked += engine }
    }

    @Test fun aTaskToTidyGoesOnlyToTheEngineAskedForAndNeverToThePhotoReader() = runTest {
        val local = Tidier("phone")
        val cloud = Tidier("cloud")
        val photos = Tidier("photos")
        val ai = RoutingAiProvider(local, mapOf(CloudAi.Google to cloud), photosOnDevice = photos)
        val task = TaskTidyRequest("ritira il pane", TaskReading("Ritira il pane"), note.now, note.zone)
        assertEquals(AiTidy.Success(TaskReading("phone")), ai.tidyTask(onPhone, task))
        assertEquals(AiTidy.Success(TaskReading("cloud")), ai.tidyTask(AiEngine.Cloud(CloudAi.Google), task))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud(CloudAi.Google)), cloud.asked)
        assertTrue(photos.asked.isEmpty())
        assertEquals(AiTidy.Unavailable, RoutingAiProvider(local, cloud = emptyMap()).tidyTask(AiEngine.Cloud(CloudAi.Google), task))
        // an engine with nothing for it says so
        assertEquals(AiTidy.Unavailable, RoutingAiProvider(Engine(AiExtraction.Failed), cloud = emptyMap()).tidyTask(onPhone, task))
    }

    @Test fun aNoteToTidyGoesOnlyToTheServicePicked() = runTest {
        fun tidier(name: String) = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
            override suspend fun tidyNote(engine: AiEngine, text: String) = NoteTidy.Success(name)
        }
        val ai = RoutingAiProvider(Engine(AiExtraction.Failed), mapOf(CloudAi.Google to tidier("google"), CloudAi.Mistral to tidier("mistral")))
        assertEquals(NoteTidy.Success("google"), ai.tidyNote(AiEngine.Cloud(CloudAi.Google), "a"))
        assertEquals(NoteTidy.Success("mistral"), ai.tidyNote(AiEngine.Cloud(CloudAi.Mistral), "a"))
        // the models on the phone don't do it
        assertEquals(NoteTidy.Unavailable, ai.tidyNote(onPhone, "a"))
    }

    @Test fun aMissingEngineIsUnavailable() = runTest {
        val local = Engine(AiExtraction.Failed)
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(local, cloud = emptyMap()).extractTasks(AiEngine.Cloud(CloudAi.Google), note))
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(onDevice = null, cloud = mapOf(CloudAi.Google to local)).extractTasks(onPhone, note))
        assertTrue(local.asked.isEmpty())
    }

    /** Reads photos as [name]; counts where it was asked. */
    private class Reader(val name: String) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading = PhotoReading.Read(name).also { asked += engine }
    }

    @Test fun aPhotoOnThePhoneGoesToItsReaderNotToTheModelAndToTheCloudOnlyWhenAsked() = runTest {
        val model = Reader("model")
        val cloud = Reader("cloud")
        val photos = Reader("phone")
        val ai = RoutingAiProvider(model, mapOf(CloudAi.Google to cloud), photosOnDevice = photos)
        assertEquals(PhotoReading.Read("phone"), ai.readPhoto(onPhone, "content://p"))
        assertEquals(PhotoReading.Read("cloud"), ai.readPhoto(AiEngine.Cloud(CloudAi.Google), "content://p"))
        assertTrue(model.asked.isEmpty())
        assertEquals(listOf<AiEngine>(onPhone), photos.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud(CloudAi.Google)), cloud.asked)
        // nothing that reads photos where the step runs
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(model, cloud = emptyMap(), photosOnDevice = null).readPhoto(AiEngine.Cloud(CloudAi.Google), "p"))
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(Engine(AiExtraction.Failed), mapOf(CloudAi.Google to cloud)).readPhoto(onPhone, "p"))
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
