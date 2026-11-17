package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavigationPersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val chosen = NavigationPreferences(searchOnTop = true).move(NavDestination.Search, -4).showing(NavDestination.Focus, false)

    @Test fun preferencesSurviveRestartBackupAndEraseRestoresDefaults() {
        testPersistence(context).use { db -> editor(db).navigation = chosen }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertEquals(chosen, store.navigation)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertEquals(NavigationPreferences(), store.navigation)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals(chosen, store.navigation)
        }
        testPersistence(context).use { db -> assertEquals(chosen, editor(db).navigation) }
    }

    @Test fun inMemoryBackupsIncludeTheConfigurationAndBadPreferencesCannotHideEverything() {
        val store = editor().apply { navigation = chosen }
        val settings = Backup.read(Backup.write(store)).settings!!
        assertEquals(chosen, NavigationPreferences.read(settings["navigationOrder"], settings["navigationHidden"], settings["searchOnTop"]))
        store.navigation = NavigationPreferences(order = listOf(NavDestination.Search), hidden = NavDestination.entries.toSet())
        assertEquals(3, store.navigation.visible.size)
        assertTrue(NavDestination.Add in store.navigation.visible)
    }
}
