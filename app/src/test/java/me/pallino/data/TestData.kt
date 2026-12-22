package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import me.pallino.AppContainer
import me.pallino.PallinoApp
import me.pallino.data.ai.AiProvider
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomPersistence
import me.pallino.data.local.RoomStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * A database in memory with the app's repositories over it, for screen tests. [store] is the data as stored now:
 * each use loads it again, and what is changed through it is saved at once, so a test can set things up and check
 * them as the screens see them.
 */
class TestData(context: Context = ApplicationProvider.getApplicationContext(), ai: AiProvider? = null) {
    val database: PallinoDatabase = PallinoDatabase.inMemory(context)
    val account = FakeAccountRepository()
    /** Where the cursor was left in each note, as the phone keeps it. */
    val cursors = FakeNoteCursorRepository()
    /** The mode chosen for each note (locked, Live or Markdown), as the phone keeps it. */
    val modes = FakeNoteModeRepository()
    val container = AppContainer(
        RoomStore(database, io = Dispatchers.Unconfined).also { it.prepare() }, account, ai = ai, noteCursors = cursors, noteModes = modes,
    )
    val store: DataEditor get() = editor(RoomPersistence(database))
}

/** [TestData] with the demo's spaces, projects, places, tasks and notes. */
fun demoData(): TestData = TestData().also { demoStore(RoomPersistence(it.database)) }

/**
 * The bar with Tasks first, so that the app opens on Tasks: for the tests of the whole app written when it always did
 * (it opens on the first tab of the bar, Home unless it was moved).
 */
val TASKS_FIRST = NavigationPreferences(listOf(NavDestination.Tasks, NavDestination.Focus, NavDestination.Timeline, NavDestination.Notes))

/** The app's own database, once the app has opened it, as [TestData.store] reads it: what the app's repositories see. */
val PallinoApp.store: DataEditor get() = runBlocking { awaitOpen() }.let { editor(RoomPersistence(database)) }
