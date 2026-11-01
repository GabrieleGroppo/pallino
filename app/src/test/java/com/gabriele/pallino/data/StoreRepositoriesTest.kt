package com.gabriele.pallino.data

import android.content.Context
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.logic.search.SearchData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The repositories on the store and the screens still on it see the same data, saved the same way. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreRepositoriesTest {
    @Test fun screensOnTheStoreAndOnRepositoriesShareTheSameDataAndPersistence() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        testPersistence(context).use { db ->
            val store = AppStore(db)
            val container = AppContainer(store)
            var observed = SearchData()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                container.observeSearchData().collect { observed = it }
            }
            val task = store.addTask(Task(TaskId.new(), Spaces[0].id, "Old screen task"))
            val note = store.addNote(Note(NoteId.new(), Spaces[0].id, "Old screen note", "Still shared"))
            container.settings.recordSearch("shared")
            Snapshot.sendApplyNotifications(); runCurrent()
            assertEquals(listOf(task), observed.tasks)
            assertEquals(listOf(note), observed.notes)
            assertEquals(Spaces.toList(), observed.spaces)
            assertEquals(listOf("shared"), observed.preferences.recentSearches)
            assertEquals(store.today, observed.today)
            store.updateTask(task.copy(title = "Edited"))
            Snapshot.sendApplyNotifications(); runCurrent()
            assertEquals("Edited", observed.tasks.single().title)
        }
        testPersistence(context).use { db ->
            val store = AppStore(db)
            assertEquals("Edited", store.tasks.single().title)
            assertEquals(listOf("shared"), store.recentSearches)
        }
    }
}
