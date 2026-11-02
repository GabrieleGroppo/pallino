package com.gabriele.pallino.data.ai.local

import com.gabriele.pallino.data.ai.LocalModel
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileLocalModelRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val content = "verified small model".toByteArray()
    private fun artifact(hash: String = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }) =
        ModelArtifact("repo", "revision", "model.litertlm", content.size.toLong(), hash)

    @Test fun activatesOnlyAfterIntegrityVerificationAndCanRemoveIt() = runTest {
        val repo = FileLocalModelRepository(folder.root, io = StandardTestDispatcher(testScheduler), artifactFor = { artifact() }, connect = { connection(content) })
        repo.download(LocalModel.Gemma4E2B)
        assertArrayEquals(content, repo.file(LocalModel.Gemma4E2B).readBytes())
        assertEquals(content.size.toLong(), repo.states.value.getValue(LocalModel.Gemma4E2B).installedBytes)
        assertFalse(folder.root.resolve("model.litertlm.part").exists())
        repo.remove(LocalModel.Gemma4E2B)
        assertFalse(repo.file(LocalModel.Gemma4E2B).exists())
    }

    @Test fun interruptionTruncationAndWrongHashNeverActivateAndCanRetry() = runTest {
        listOf("cancel", "short", "hash").forEach { failure ->
            var first = true
            val repo = FileLocalModelRepository(folder.newFolder(), io = StandardTestDispatcher(testScheduler), artifactFor = { artifact() }, connect = {
                if (first) {
                    first = false
                    when (failure) {
                        "cancel" -> throw CancellationException("Interrupted")
                        "short" -> connection(content.copyOf(2))
                        else -> connection(ByteArray(content.size))
                    }
                } else connection(content)
            })
            runCatching { repo.download(LocalModel.Gemma4E2B) }
            assertFalse(repo.file(LocalModel.Gemma4E2B).exists())
            assertEquals(null, repo.states.value.getValue(LocalModel.Gemma4E2B).downloadedBytes)
            assertFalse(repo.file(LocalModel.Gemma4E2B).parentFile!!.resolve("model.litertlm.part").exists())
            repo.download(LocalModel.Gemma4E2B)
            assertTrue(repo.file(LocalModel.Gemma4E2B).exists())
        }
    }

    @Test fun refreshCleansAbandonedTemporaryFiles() = runTest {
        folder.root.resolve("model.litertlm.part").writeText("interrupted")
        val repo = FileLocalModelRepository(folder.root, io = StandardTestDispatcher(testScheduler), artifactFor = { artifact() })
        repo.refresh()
        assertFalse(folder.root.resolve("model.litertlm.part").exists())
        assertEquals(0L, repo.states.value.getValue(LocalModel.Gemma4E2B).installedBytes)
    }

    @Test fun missingModelAndOversizedInputAreDistinctWithoutLoadingTheRuntime() = runTest {
        val repo = FileLocalModelRepository(folder.root, io = StandardTestDispatcher(testScheduler))
        val provider = LiteRtAiProvider(repo, StandardTestDispatcher(testScheduler), preferGpu = false)
        val today = java.time.LocalDate.of(2026, 11, 2)
        val zone = java.time.ZoneId.of("Europe/Rome")
        val qwen = com.gabriele.pallino.data.ai.AiEngine.OnDevice(LocalModel.Qwen3Small)
        assertEquals(com.gabriele.pallino.data.ai.AiExtraction.ModelMissing, provider.extractTasks(qwen, com.gabriele.pallino.data.ai.TaskExtractionRequest("note", today.atTime(9, 0), zone)))
        assertEquals(com.gabriele.pallino.data.ai.AiExtraction.InputTooLong(6000), provider.extractTasks(qwen, com.gabriele.pallino.data.ai.TaskExtractionRequest("è".repeat(3001), today.atTime(9, 0), zone)))
        assertEquals(com.gabriele.pallino.data.ai.AiExtraction.Unavailable, provider.extractTasks(com.gabriele.pallino.data.ai.AiEngine.Cloud, com.gabriele.pallino.data.ai.TaskExtractionRequest("note", today.atTime(9, 0), zone)))
        assertFalse(repo.file(LocalModel.Qwen3Small).exists())
    }

    private fun connection(bytes: ByteArray) = object : HttpURLConnection(URL("https://example.com/model")) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream() = ByteArrayInputStream(bytes)
    }
}
