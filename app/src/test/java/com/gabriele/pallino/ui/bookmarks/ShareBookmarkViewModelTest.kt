package com.gabriele.pallino.ui.bookmarks

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.bookmarks.*
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShareBookmarkViewModelTest {
    private val models = ViewModelStore()
    private val personal = Space("Personal")
    private val work = Space("Work")
    private val spaces = FakeSpaceRepository(listOf(personal, work))
    private val notes = FakeNoteRepository()
    private val settings = FakeSettingsRepository().apply { settings.value = settings.value.copy(currentSpace = work.id) }
    private val reading = Project(ProjectId("reading"), work.id, "Reading")
    private val home = Project(ProjectId("home"), personal.id, "Home")
    private val projects = FakeProjectRepository(listOf(reading, home))
    private val input = SharedBookmark("https://example.org/page", "Shared title", "#reading")
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun clear() { models.clear(); Dispatchers.resetMain() }

    private fun model(saved: SavedStateHandle = SavedStateHandle(), repository: NoteRepository = notes,
        previews: BookmarkPreviewRepository = BookmarkPreviewRepository { null }): ShareBookmarkViewModel =
        ShareBookmarkViewModel(input, saved, repository, spaces, settings, previews, projects).also { models.put("share", it) }

    @Test fun defaultsToCurrentSpaceButSavesOnlyOnceInTheSpaceChosenByTheUser() = runTest {
        val model = model(previews = { BookmarkPreview(it, "Web title", "Description", "https://example.org/image.jpg") })
        runCurrent()
        assertEquals(work.id, model.uiState.value.spaceId)
        model.onAction(ShareBookmarkAction.SpacePicked(personal.id))
        model.onAction(ShareBookmarkAction.Save)
        model.onAction(ShareBookmarkAction.Save)
        runCurrent()
        val note = notes.notes.value.single()
        assertEquals(personal.id, note.space)
        assertEquals(NoteType.Bookmark, note.type)
        assertEquals("Shared title", note.title)
        assertEquals("https://example.org/image.jpg", BookmarkMarkdown.read(note.body)!!.imageUrl)
        assertEquals("#reading", BookmarkMarkdown.notes(note.body))
        assertEquals("Personal", model.uiState.value.savedIn)
        // A share's choice doesn't alter the main editor's selected space.
        assertEquals(work.id, settings.settings.value.currentSpace)
    }

    @Test fun savesWithoutWaitingForAnUnavailableOrSlowPreview() = runTest {
        val model = model(previews = { awaitCancellation() })
        runCurrent()
        assertTrue(model.uiState.value.loadingPreview)
        model.onAction(ShareBookmarkAction.Save)
        runCurrent()
        assertEquals(input.url, BookmarkMarkdown.read(notes.notes.value.single().body)!!.url)
        assertEquals("Work", model.uiState.value.savedIn)
    }

    @Test fun restoredDraftKeepsEditsAndCompletedShareDoesNotSaveAgain() = runTest {
        val saved = SavedStateHandle()
        val first = model(saved)
        runCurrent()
        first.onAction(ShareBookmarkAction.TitleChanged("My title"))
        first.onAction(ShareBookmarkAction.NotesChanged("My notes"))
        first.onAction(ShareBookmarkAction.SpacePicked(personal.id))
        val restored = model(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        runCurrent()
        assertEquals("My title", restored.uiState.value.title)
        assertEquals("My notes", restored.uiState.value.notes)
        assertEquals(personal.id, restored.uiState.value.spaceId)
        restored.onAction(ShareBookmarkAction.Save)
        runCurrent()
        val completed = model(SavedStateHandle(mapOf("done" to "Personal")))
        runCurrent()
        completed.onAction(ShareBookmarkAction.Save)
        runCurrent()
        assertEquals(1, notes.notes.value.size)
    }

    @Test fun invalidLinksAndRemovedSpacesCannotBeSavedAndFailuresCanBeRetried() = runTest {
        var fail = true
        val repository = object : NoteRepository by notes {
            override suspend fun add(note: Note): Note {
                if (fail) throw java.io.IOException("Unavailable")
                return notes.add(note)
            }
        }
        val model = model(repository = repository)
        runCurrent()
        model.onAction(ShareBookmarkAction.UrlChanged("file:///tmp/secret"))
        assertFalse(model.uiState.value.canSave)
        model.onAction(ShareBookmarkAction.Save)
        assertTrue(notes.notes.value.isEmpty())
        model.onAction(ShareBookmarkAction.UrlChanged(input.url))
        spaces.spaces.value = listOf(personal)
        runCurrent()
        assertFalse(model.uiState.value.canSave)
        model.onAction(ShareBookmarkAction.SpacePicked(personal.id))
        model.onAction(ShareBookmarkAction.Save)
        runCurrent()
        assertNotNull(model.uiState.value.error)
        assertTrue(model.uiState.value.canSave)
        fail = false
        model.onAction(ShareBookmarkAction.Save)
        runCurrent()
        assertEquals(1, notes.notes.value.size)
    }

    @Test fun latePreviewsCannotReplaceANewerLinkOrAnEditedTitle() = runTest {
        val gate = CompletableDeferred<Unit>()
        val model = model(previews = { url ->
            if (url == input.url) withContext(NonCancellable) { gate.await() }
            BookmarkPreview(url, "Website title")
        })
        runCurrent()
        model.onAction(ShareBookmarkAction.UrlChanged("https://other.org"))
        model.onAction(ShareBookmarkAction.UrlLeft)
        model.onAction(ShareBookmarkAction.TitleChanged("Keep my title"))
        runCurrent()
        gate.complete(Unit); runCurrent()
        assertEquals("https://other.org", model.uiState.value.preview!!.url)
        assertEquals("Keep my title", model.uiState.value.title)
    }

    @Test fun nothingIsAskedOfTheSiteWhileTheLinkIsTyped() = runTest {
        val asked = mutableListOf<String>()
        val model = model(previews = { asked += it; null })
        runCurrent()
        assertEquals(listOf(input.url), asked)
        "https://goo".forEachIndexed { i, _ -> model.onAction(ShareBookmarkAction.UrlChanged("https://goo".take(i + 1))) }
        advanceUntilIdle()
        model.onAction(ShareBookmarkAction.UrlLeft)
        runCurrent()
        assertEquals(listOf(input.url), asked)
        // a complete address, left: once, and not again when left again
        model.onAction(ShareBookmarkAction.UrlChanged("https://google.com"))
        model.onAction(ShareBookmarkAction.UrlLeft)
        runCurrent()
        model.onAction(ShareBookmarkAction.UrlLeft)
        runCurrent()
        assertEquals(listOf(input.url, "https://google.com"), asked)
        assertTrue(model.uiState.value.previewProblem)
        // a tap tries again
        model.onAction(ShareBookmarkAction.LoadPreview)
        runCurrent()
        assertEquals(listOf(input.url, "https://google.com", "https://google.com"), asked)
    }

    @Test fun theProjectIsOneOfTheChosenSpacesAndGoesWithTheBookmark() = runTest {
        val saved = SavedStateHandle()
        val model = model(saved)
        runCurrent()
        assertEquals(listOf(reading), model.uiState.value.spaceProjects)
        // another space's project isn't taken
        model.onAction(ShareBookmarkAction.ProjectPicked(home.id))
        assertNull(model.uiState.value.project)
        model.onAction(ShareBookmarkAction.ProjectPicked(reading.id))
        assertEquals(reading, model.uiState.value.project)
        // kept when the activity is made again (the model before it is cleared)
        val restored = model(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        runCurrent()
        assertEquals(reading, restored.uiState.value.project)
        // a space changed drops it
        restored.onAction(ShareBookmarkAction.SpacePicked(personal.id))
        assertNull(restored.uiState.value.project)
        restored.onAction(ShareBookmarkAction.SpacePicked(work.id))
        restored.onAction(ShareBookmarkAction.ProjectPicked(reading.id))
        restored.onAction(ShareBookmarkAction.Save)
        runCurrent()
        assertEquals(reading.id, notes.notes.value.single().projectId)
    }
}
