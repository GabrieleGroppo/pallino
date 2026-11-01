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
class RecentSearchesTest {
    @Test fun recentSearchesPersistDeduplicateAndKeepOnlyThree() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SqlitePersistence(context).use { db ->
            val store = AppStore(db)
            listOf("  alpha  ", "beta", "gamma", "delta", "BETA", "  ").forEach(store::recordSearch)
            assertEquals(listOf("BETA", "delta", "gamma"), store.recentSearches)
        }
        SqlitePersistence(context).use { db ->
            val store = AppStore(db)
            assertEquals(listOf("BETA", "delta", "gamma"), store.recentSearches)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertTrue(store.recentSearches.isEmpty())
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals(listOf("BETA", "delta", "gamma"), store.recentSearches)
        }
    }
}
