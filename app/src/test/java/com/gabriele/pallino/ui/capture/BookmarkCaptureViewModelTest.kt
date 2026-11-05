package com.gabriele.pallino.ui.capture

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.data.bookmarks.BookmarkPreviewRepository
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarkCaptureViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun clear() { models.clear(); Dispatchers.resetMain() }

    private fun TestScope.model(previews: BookmarkPreviewRepository): CaptureViewModel {
        val model = CaptureViewModel(FakeTaskRepository(), FakeNoteRepository(), FakeSpaceRepository(listOf(Space("Personal"))),
            FakeProjectRepository(), FakePlaceRepository(), FakeSettingsRepository(), Messages(backgroundScope), previews)
        models.put("capture", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        runCurrent()
        return model
    }

    @Test fun previewsNormalizeTheUrlAndOfflineFailuresKeepItSaveable() = runTest {
        var requested = ""
        val model = model { url -> requested = url; null }
        model.onAction(CaptureAction.PreviewBookmark("example.org/article"))
        runCurrent()
        assertEquals("https://example.org/article", requested)
        assertEquals(requested, model.uiState.value.bookmarkUrl)
        assertNull(model.uiState.value.bookmarkPreview)
        assertFalse(model.uiState.value.bookmarkLoading)
        assertTrue(model.uiState.value.bookmarkFailed)
        model.onAction(CaptureAction.PreviewBookmark("file:///tmp/page"))
        runCurrent()
        assertNull(model.uiState.value.bookmarkUrl)
        assertFalse(model.uiState.value.bookmarkFailed)
    }

    @Test fun aPreviewNobodyTappedForIsOnlyForACompleteAddressWithoutOne() = runTest {
        val asked = mutableListOf<String>()
        val model = model { url -> asked += url; null }
        listOf("goo", "https://goo", "https://example.c", "file:///tmp/page").forEach {
            model.onAction(CaptureAction.PreviewBookmark(it, asked = false))
        }
        runCurrent()
        assertTrue(asked.isEmpty())
        model.onAction(CaptureAction.PreviewBookmark("example.org", asked = false))
        runCurrent()
        // left again, or pasted again: not asked twice, even when it failed
        model.onAction(CaptureAction.PreviewBookmark("https://example.org", asked = false))
        runCurrent()
        assertEquals(listOf("https://example.org"), asked)
        // a tap asks again, and asks for an address without a dot too
        model.onAction(CaptureAction.PreviewBookmark("https://example.org"))
        runCurrent()
        model.onAction(CaptureAction.PreviewBookmark("http://intranet"))
        runCurrent()
        assertEquals(listOf("https://example.org", "https://example.org", "http://intranet"), asked)
    }

    @Test fun aSlowOldRequestCannotReplaceTheNewPreviewOrResurrectAClearedOne() = runTest {
        val slow = CompletableDeferred<Unit>()
        val model = model { url ->
            if (url.endsWith("old")) withContext(NonCancellable) { slow.await() }
            BookmarkPreview(url, url.substringAfterLast('/'))
        }
        model.onAction(CaptureAction.PreviewBookmark("https://example.org/old"))
        runCurrent()
        assertTrue(model.uiState.value.bookmarkLoading)
        model.onAction(CaptureAction.PreviewBookmark("https://example.org/new"))
        runCurrent()
        assertEquals("new", model.uiState.value.bookmarkPreview?.title)
        slow.complete(Unit)
        runCurrent()
        assertEquals("new", model.uiState.value.bookmarkPreview?.title)
        model.onAction(CaptureAction.ClearBookmarkPreview)
        runCurrent()
        assertNull(model.uiState.value.bookmarkPreview)
        assertNull(model.uiState.value.bookmarkUrl)
    }
}
