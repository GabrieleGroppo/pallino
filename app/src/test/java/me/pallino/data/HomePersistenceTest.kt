package me.pallino.data

import me.pallino.data.settings.HomeSection
import me.pallino.data.settings.HomeShortcut
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomePersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    @Test fun whatHomeShowsAndItsShortcutsSurviveRestartAndBackup() {
        val sections = listOf(HomeSection.Recent, HomeSection.Shortcuts, HomeSection.Overdue)
        val shortcuts = listOf(HomeShortcut.Project(ProjectId("p"), notes = true), HomeShortcut.Note(NoteId("n")))
        testPersistence(context).use { db -> editor(db).apply { homeSections = sections; homeShortcuts = shortcuts } }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertEquals(sections to shortcuts, store.homeSections to store.homeShortcuts)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertEquals(HomeSection.Default to emptyList<HomeShortcut>(), store.homeSections to store.homeShortcuts)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals(sections to shortcuts, store.homeSections to store.homeShortcuts)
        }
        val memory = editor().apply { homeShortcuts = shortcuts }
        assertEquals(shortcuts, HomeShortcut.read(Backup.read(Backup.write(memory)).settings!!["homeShortcuts"]))
    }

    @Test fun shortcutsAreReadAsTheyWereSaved() {
        val all = listOf(
            HomeShortcut.Note(NoteId("a, \"b\"")), HomeShortcut.Project(ProjectId("p"), notes = true),
            HomeShortcut.Space(UNIVERSITY, notes = false), HomeShortcut.Space(UNIVERSITY, notes = true, loose = true),
        )
        assertEquals(all, HomeShortcut.read(HomeShortcut.encode(all)))
        assertEquals(emptyList<HomeShortcut>(), HomeShortcut.read(null))
        assertEquals(emptyList<HomeShortcut>(), HomeShortcut.read("not json"))
        // one of a later version, or there twice
        assertEquals(listOf(HomeShortcut.Note(NoteId("n"))), HomeShortcut.read("[{\"place\":\"x\"},{\"note\":\"n\"},{\"note\":\"n\"}]"))
    }
}
