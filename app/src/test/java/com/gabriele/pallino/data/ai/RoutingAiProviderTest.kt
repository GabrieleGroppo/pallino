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
        val ai = RoutingAiProvider(local, cloud)
        assertEquals(AiExtraction.Success(emptyList()), ai.extractTasks(onPhone, note))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertTrue(cloud.asked.isEmpty())
        // a cloud failure stays a failure: the note isn't moved to the phone, nor the other way round
        assertEquals(AiExtraction.KeyMissing, ai.extractTasks(AiEngine.Cloud, note))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud), cloud.asked)
    }

    /** Tidies tasks as [name] would; counts where it was asked. */
    private class Tidier(val name: String) : AiProvider {
        val asked = mutableListOf<AiEngine>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun prettifyTask(engine: AiEngine, request: TaskPrettifyRequest): AiPrettify =
            AiPrettify.Success(TaskReading(name)).also { asked += engine }
    }

    @Test fun aTaskToTidyGoesOnlyToTheEngineAskedForAndNeverToThePhotoReader() = runTest {
        val local = Tidier("phone")
        val cloud = Tidier("cloud")
        val photos = Tidier("photos")
        val ai = RoutingAiProvider(local, cloud, photosOnDevice = photos)
        val task = TaskPrettifyRequest("ritira il pane", TaskReading("Ritira il pane"), note.now, note.zone)
        assertEquals(AiPrettify.Success(TaskReading("phone")), ai.prettifyTask(onPhone, task))
        assertEquals(AiPrettify.Success(TaskReading("cloud")), ai.prettifyTask(AiEngine.Cloud, task))
        assertEquals(listOf<AiEngine>(onPhone), local.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud), cloud.asked)
        assertTrue(photos.asked.isEmpty())
        assertEquals(AiPrettify.Unavailable, RoutingAiProvider(local, cloud = null).prettifyTask(AiEngine.Cloud, task))
        // an engine with nothing for it says so
        assertEquals(AiPrettify.Unavailable, RoutingAiProvider(Engine(AiExtraction.Failed), cloud = null).prettifyTask(onPhone, task))
    }

    @Test fun aMissingEngineIsUnavailable() = runTest {
        val local = Engine(AiExtraction.Failed)
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(local, cloud = null).extractTasks(AiEngine.Cloud, note))
        assertEquals(AiExtraction.Unavailable, RoutingAiProvider(onDevice = null, cloud = local).extractTasks(onPhone, note))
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
        val ai = RoutingAiProvider(model, cloud, photosOnDevice = photos)
        assertEquals(PhotoReading.Read("phone"), ai.readPhoto(onPhone, "content://p"))
        assertEquals(PhotoReading.Read("cloud"), ai.readPhoto(AiEngine.Cloud, "content://p"))
        assertTrue(model.asked.isEmpty())
        assertEquals(listOf<AiEngine>(onPhone), photos.asked)
        assertEquals(listOf<AiEngine>(AiEngine.Cloud), cloud.asked)
        // nothing that reads photos where the step runs
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(model, cloud = null, photosOnDevice = null).readPhoto(AiEngine.Cloud, "p"))
        assertEquals(PhotoReading.Unavailable, RoutingAiProvider(Engine(AiExtraction.Failed), cloud).readPhoto(onPhone, "p"))
    }
}
