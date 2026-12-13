package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileFoldedSpacesRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "menu-folded-spaces.json")
    private fun repository() = FileFoldedSpacesRepository(file, Dispatchers.Unconfined)

    @Test fun theSpacesFoldedAwayAreReadBackAfterTheAppWasClosed() = runTest {
        assertTrue(repository().read().isEmpty())
        val folds = repository()
        folds.write(setOf(SpaceId("uni"), SpaceId("home")))
        folds.write(setOf(SpaceId("uni")))
        // by another repository, as after the app is closed
        assertEquals(setOf(SpaceId("uni")), repository().read())
        repository().write(emptySet())
        assertTrue(repository().read().isEmpty())
    }

    @Test fun aFileItCantReadIsLikeNone() = runTest {
        file.writeText("not json")
        assertTrue(repository().read().isEmpty())
        file.writeText("""{"version":99,"folded":["uni"]}""")
        assertTrue(repository().read().isEmpty())
        // and writing starts it again
        repository().write(setOf(SpaceId("uni")))
        assertEquals(setOf(SpaceId("uni")), repository().read())
    }
}
