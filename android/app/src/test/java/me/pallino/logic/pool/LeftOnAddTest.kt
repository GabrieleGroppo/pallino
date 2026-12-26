package me.pallino.logic.pool

import kotlinx.coroutines.test.runTest
import me.pallino.data.FakeCaptureDraftRepository
import me.pallino.data.FakeNoteRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.capture.CaptureDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a version with Add left unsaved is kept, once, whoever opens the app next. */
class LeftOnAddTest {
    private val home = SpaceId("home")
    private val notes = FakeNoteRepository()
    private val settings = FakeSettingsRepository()

    private fun left(draft: CaptureDraft?): Pair<FakeCaptureDraftRepository, LeftOnAdd> {
        val drafts = FakeCaptureDraftRepository(draft)
        return drafts to LeftOnAdd(drafts, notes, FakeSpaceRepository(listOf(Space("Home", palette = 0, id = home))), settings)
    }

    @Test fun aNoteIsANoteLedByItsOldTitleAndATaskIsGivenBack() = runTest {
        settings.settings.value = settings.settings.value.copy(firstName = "Ada", currentSpace = null)
        val (drafts, leftOnAdd) = left(CaptureDraft(isNote = true, task = " Buy milk tomorrow", title = "Shelves", body = "Two metres"))
        val found = leftOnAdd()!!
        assertEquals("Buy milk tomorrow", found.task)
        val note = notes.notes.value.single()
        assertEquals(listOf(found.note, home, "Shelves", "# Shelves\n\nTwo metres"), listOf(note.id, note.space, note.title, note.body))
        assertNull(drafts.draft)
        // once
        assertNull(leftOnAdd())
        assertEquals(1, notes.notes.value.size)
    }

    @Test fun nothingIsMadeOfNothingNorOfWhatWasErased() = runTest {
        settings.settings.value = settings.settings.value.copy(firstName = "Ada")
        assertNull(left(CaptureDraft(isNote = true)).second())
        settings.settings.value = settings.settings.value.copy(firstName = "")
        val (drafts, leftOnAdd) = left(CaptureDraft(body = "Words of who was here before"))
        assertNull(leftOnAdd())
        assertNull(drafts.draft)
        assertEquals(0, notes.notes.value.size)
    }
}
