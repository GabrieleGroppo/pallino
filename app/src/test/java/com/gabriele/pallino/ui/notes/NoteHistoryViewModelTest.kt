package com.gabriele.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.NoteVersion
import com.gabriele.pallino.data.notes.NoteVersionRepository
import com.gabriele.pallino.data.notes.VersionsResult
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NoteHistoryViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val at = Instant.parse("2026-11-17T10:00:00Z")
    private val kept = NoteVersion("v1", "Essay", null, 10, at, at, lost = false, author = "Anna")

    private class Versions(val list: VersionsResult<List<NoteVersion>>, val one: NoteVersion) : NoteVersionRepository {
        val restored = mutableListOf<String>()
        override fun observeAvailable() = flowOf(true)
        override suspend fun versions(note: NoteId) = list
        override suspend fun version(note: NoteId, version: String) = VersionsResult.Done(one.copy(body = "draft one"))
        override suspend fun restore(note: NoteId, version: String) = VersionsResult.Done(Unit).also { restored += version }
    }

    private lateinit var messages: Messages
    private fun TestScope.model(v: Versions) = NoteHistoryViewModel(NoteId("n"), v, Messages(backgroundScope).also { messages = it }, backgroundScope)
        .also { models.put("history", it); runCurrent() }

    @Test fun theListComesAndOneVersionOpensWithItsText() = runTest {
        val model = model(Versions(VersionsResult.Done(listOf(kept)), kept))
        assertEquals(listOf(kept), model.uiState.value.versions)
        model.onAction(NoteHistoryAction.Open("v1"))
        runCurrent()
        assertEquals("draft one", model.uiState.value.open?.body)
        model.onAction(NoteHistoryAction.Back)
        assertEquals(null, model.uiState.value.open)
    }

    @Test fun restoringSaysSoAndCloses() = runTest {
        val v = Versions(VersionsResult.Done(listOf(kept)), kept)
        val model = model(v)
        model.onAction(NoteHistoryAction.Restore("v1"))
        runCurrent()
        assertEquals(listOf("v1"), v.restored)
        assertTrue(model.uiState.value.restored)
        assertEquals("Text restored: the one it replaced is in the history", messages.current.value?.text)
    }

    @Test fun aNoteNotOnTheAccountSaysWhy() = runTest {
        val state = model(Versions(VersionsResult.NotOnAccount, kept)).uiState.value
        assertTrue(state.versions.isEmpty())
        assertEquals("The note hasn't reached your Pallino Cloud account yet: its history starts there", state.problem)
    }
}
