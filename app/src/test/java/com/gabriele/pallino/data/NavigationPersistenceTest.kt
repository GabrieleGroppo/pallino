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
    private val chosen = NavigationPreferences().move(NavDestination.Search, -4).showing(NavDestination.Focus, false)

    @Test fun preferencesSurviveRestartBackupAndEraseRestoresDefaults() {
        SqlitePersistence(context).use { db -> AppStore(db).navigation = chosen }
        SqlitePersistence(context).use { db ->
            val store = AppStore(db)
            assertEquals(chosen, store.navigation)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertEquals(NavigationPreferences(), store.navigation)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals(chosen, store.navigation)
        }
        SqlitePersistence(context).use { db -> assertEquals(chosen, AppStore(db).navigation) }
    }

    @Test fun inMemoryBackupsIncludeTheConfigurationAndBadPreferencesCannotHideEverything() {
        val store = AppStore().apply { navigation = chosen }
        val settings = Backup.read(Backup.write(store)).settings!!
        assertEquals(chosen, NavigationPreferences.read(settings["navigationOrder"], settings["navigationHidden"]))
        store.navigation = NavigationPreferences(order = listOf(NavDestination.Search), hidden = NavDestination.entries.toSet())
        assertEquals(3, store.navigation.visible.size)
        assertTrue(NavDestination.Add in store.navigation.visible)
    }
}
