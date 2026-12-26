package me.pallino.data

import me.pallino.data.settings.SavedNoteFilter
import me.pallino.data.settings.SavedNoteFilters
import me.pallino.logic.NO_TAG
import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedNoteFiltersTest {
    private val shopping = SavedNoteFilter("Shopping", NoteFilters(tag = "shopping"), id = "1")
    private val open = SavedNoteFilter("To finish", NoteFilters(content = NoteContent.Open), id = "2")
    private val both = SavedNoteFilters().with(shopping).with(open)

    @Test fun whatIsKeptIsReadBackAsItWas() {
        val untagged = SavedNoteFilter("Untagged", NoteFilters(tag = NO_TAG), id = "3")
        assertEquals(both.with(untagged), SavedNoteFilters.read(both.with(untagged).encode()))
    }

    @Test fun whatCantBeReadIsLeftOut() {
        assertEquals(SavedNoteFilters(), SavedNoteFilters.read(null))
        assertEquals(SavedNoteFilters(), SavedNoteFilters.read("not json"))
        // the kind earlier versions kept (text notes, lists or bookmarks) isn't read; a filter with no name isn't one
        val read = SavedNoteFilters.read("""[{"id":"9","name":"New","kind":"Drawings","tag":"x"},{"id":"8","name":" "},3]""")
        assertEquals(listOf(SavedNoteFilter("New", NoteFilters(tag = "x"), id = "9")), read.all)
        // Lists, gone when lists became a note's, counts as any too
        assertEquals(NoteFilters(tag = "x"), SavedNoteFilters.read("""[{"id":"1","name":"Old","kind":"Lists","tag":"x"}]""").all.single().filters)
    }

    @Test fun aFilterForPinnedNotesOnlyGoesWithPinsAndTheRestOfAnotherStays() {
        val read = SavedNoteFilters.read(
            """[{"id":"1","name":"Pinned","pin":"Pinned","content":"Any"},{"id":"2","name":"To finish","pin":"Pinned","content":"Open"}]""",
        )
        assertEquals(listOf(SavedNoteFilter("To finish", NoteFilters(content = NoteContent.Open), id = "2")), read.all)
    }

    @Test fun theProjectIsNotKept() {
        assertNull(SavedNoteFilters().with(shopping.copy(filters = shopping.filters.copy(project = "p"))).all.single().filters.project)
    }

    @Test fun aNameIsThereOnceAndABlankOneChangesNothing() {
        val again = SavedNoteFilter(" shopping ", NoteFilters(tag = "food"), id = "7")
        assertEquals(listOf("shopping" to "food", "To finish" to null), both.with(again).all.map { it.name to it.filters.tag })
        assertEquals(both, both.with(SavedNoteFilter("  ", NoteFilters(tag = "food"))))
    }

    @Test fun aRenamedOneKeepsItsPlaceAndADeletedOneGoesBackToIts() {
        assertEquals(listOf("Food", "To finish"), both.with(shopping.copy(name = "Food")).all.map { it.name })
        val without = both.without("1")
        assertEquals(listOf("To finish"), without.all.map { it.name })
        assertEquals(both, without.with(shopping, at = 0))
    }
}
