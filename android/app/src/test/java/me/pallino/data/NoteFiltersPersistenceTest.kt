package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import me.pallino.data.settings.SavedNoteFilter
import me.pallino.data.settings.SavedNoteFilters
import me.pallino.data.settings.SavedTaskFilter
import me.pallino.data.settings.SavedTaskFilters
import me.pallino.logic.*
import me.pallino.logic.TaskFilters
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteFiltersPersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val filters = NoteFilters(NO_PROJECT, NO_TAG, NoteContent.Open)

    @Test fun theFiltersKeptSurviveARestartAndABackupAndEraseForgetsThem() {
        val kept = SavedNoteFilters().with(SavedNoteFilter("To finish", filters.copy(project = null)))
        val a = editor(testPersistence(context))
        a.savedNoteFilters = kept
        val forTasks = SavedTaskFilters().with(SavedTaskFilter("Urgent", TaskFilters(prio = 1)))
        a.savedTaskFilters = forTasks
        val b = editor(testPersistence(context))
        assertEquals(kept, b.savedNoteFilters)
        val backup = Backup.read(Backup.write(b))
        b.eraseAll()
        assertEquals(SavedNoteFilters(), b.savedNoteFilters)
        assertEquals(SavedTaskFilters(), b.savedTaskFilters)
        b.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
        assertEquals(kept, b.savedNoteFilters)
        assertEquals(forTasks, b.savedTaskFilters)
        // in memory too
        val memory = editor().apply { savedNoteFilters = kept }
        assertEquals(kept, SavedNoteFilters.read(Backup.read(Backup.write(memory)).settings!!["savedNoteFilters"]))
    }
}
