package com.gabriele.pallino.data

import android.content.Context
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoriesTest {
    @Test fun bothOldAndMigratedCallersShareTheSameDataAndPersistence() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        testPersistence(context).use { db ->
            val store = AppStore(db)
            val repositories = AppRepositories(store)
            var observed = repositories.search.current()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                repositories.search.changes.collect { observed = it }
            }
            val task = repositories.tasks.add(Task(tid(0), sid(0), "Repository task"))
            val note = store.addNote(Note(NoteId(""), sid(0), "Legacy note", "Still shared"))
            repositories.settings.recordSearch("shared")
            Snapshot.sendApplyNotifications(); runCurrent()
            assertEquals(listOf(task), observed.tasks)
            assertEquals(listOf(note), observed.notes)
            assertEquals(listOf("shared"), observed.preferences.recentSearches)
            store.updateTask(task.copy(title = "Edited by legacy screen"))
            repositories.notes.update(note.copy(title = "Edited by migrated screen"))
            Snapshot.sendApplyNotifications(); runCurrent()
            assertEquals("Edited by legacy screen", observed.tasks.single().title)
            assertEquals("Edited by migrated screen", store.notes.single().title)
            val restored = Backup.read(Backup.write(store))
            assertEquals(store.tasks.toList(), restored.tasks)
            assertEquals(store.notes.toList(), restored.notes)
        }
        testPersistence(context).use { db ->
            val repositories = AppRepositories(AppStore(db))
            assertEquals("Edited by legacy screen", repositories.tasks.current().single().title)
            assertEquals("Edited by migrated screen", repositories.notes.current().single().title)
            assertEquals(listOf("shared"), repositories.settings.current().recentSearches)
        }
    }
}
