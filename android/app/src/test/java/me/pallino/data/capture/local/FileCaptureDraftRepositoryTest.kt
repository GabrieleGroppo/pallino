package me.pallino.data.capture.local

import me.pallino.data.ProjectId
import me.pallino.data.capture.CaptureDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileCaptureDraftRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "add-draft.json")
    private fun repository(at: File = file) = FileCaptureDraftRepository(at, Dispatchers.Unconfined)
    private val everything = CaptureDraft(
        isNote = true, task = "Call \"Ada\"", title = "Titolo è",
        body = "# Testo\n- [ ] a\r\n\$x^2\$ 😀",
        project = ProjectId("p1"),
    )

    @Test fun whatIsWrittenIsReadBackWhole() = runTest {
        repository().write(everything)
        // by another repository, as after the app is closed
        assertEquals(everything, repository().read())
    }

    /** What an earlier version wrote of a list or a bookmark isn't read: the rest of the draft is. */
    @Test fun anEarlierVersionsListOrBookmarkIsLeftOut() = runTest {
        file.writeText("""{"version":1,"isNote":true,"isList":true,"title":"Groceries","list":"- [ ] milk","bookmarkUrl":"https://x.org","task":"Call"}""")
        assertEquals(CaptureDraft(isNote = true, title = "Groceries", task = "Call"), repository().read())
    }

    @Test fun aDraftWithoutAProjectHasNone() = runTest {
        repository().write(CaptureDraft(task = "a"))
        assertNull(repository().read()!!.project)
    }

    @Test fun thereIsNoneAtFirst() = runTest {
        assertNull(repository().read())
    }

    @Test fun clearingLeavesNone() = runTest {
        val drafts = repository()
        drafts.write(everything)
        drafts.clear()
        assertNull(drafts.read())
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }

    @Test fun clearingWhenThereIsNoneIsNothing() = runTest {
        repository().clear()
        assertNull(repository().read())
    }

    @Test fun theLastOneTakesThePlaceOfTheOneBefore() = runTest {
        val drafts = repository()
        drafts.write(everything)
        drafts.write(CaptureDraft(task = "newer"))
        assertEquals(CaptureDraft(task = "newer"), drafts.read())
    }

    @Test fun whatCantBeReadIsNoDraft() = runTest {
        file.writeText("{ half a fil")
        assertNull(repository().read())
    }

    @Test fun aDraftFromALaterVersionIsLeftOut() = runTest {
        file.writeText("""{"version":2,"task":"from the future"}""")
        assertNull(repository().read())
    }

    /** A crash halfway through a write leaves a ".new" file beside the good one. */
    @Test fun aWriteCutHalfwayLeavesTheLastOne() = runTest {
        val drafts = repository()
        drafts.write(CaptureDraft(task = "safe"))
        File(folder.root, "add-draft.json.new").writeText("{ half a fil")
        assertEquals(CaptureDraft(task = "safe"), repository().read())
    }

    @Test fun nowhereToWriteIsNoFailure() = runTest {
        val notAFolder = folder.newFile("in-the-way")
        repository(File(notAFolder, "add-draft.json")).write(everything)
    }
}
