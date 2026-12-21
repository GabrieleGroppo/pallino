package me.pallino.ui.workspace

import me.pallino.data.PERSONAL
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.UNIVERSITY
import me.pallino.logic.NO_PROJECT
import me.pallino.ui.menu.MenuCount
import me.pallino.ui.menu.MenuProject
import me.pallino.ui.menu.MenuSpace
import me.pallino.ui.menu.SideMenuUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkspacePathsTest {
    private val university = Space("University", id = UNIVERSITY)
    private val personal = Space("Personal", 1, id = PERSONAL)
    private val thesis = Project(ProjectId("thesis"), UNIVERSITY, "Thesis", icon = "book")
    private val folders = SideMenuUiState(
        isLoading = false,
        all = MenuCount(5, 3),
        spaces = listOf(
            MenuSpace(university, MenuCount(4, 2), inbox = MenuCount(1, 1), projects = listOf(MenuProject(thesis, MenuCount(3, 1)))),
            MenuSpace(personal, MenuCount(1, 1), inbox = MenuCount(1, 1), projects = emptyList()),
        ),
    )

    @Test fun thePathOfAnOverviewIsItsSectionItsSpaceAndItsProject() {
        assertEquals(listOf("tasks"), crumbs(WorkspaceSection.Tasks, null).map { it.label })
        val inProject = crumbs(WorkspaceSection.Notes, university, thesis)
        assertEquals(listOf("notes", "University", "Thesis"), inProject.map { it.label })
        assertEquals(listOf(CrumbKind.Section, CrumbKind.Space, CrumbKind.Project), inProject.map { it.kind })
        // each folder leads to itself: the section to all the spaces, the space to all of it
        assertEquals(
            listOf(
                PathTarget.Overview(WorkspaceSection.Notes),
                PathTarget.Overview(WorkspaceSection.Notes, UNIVERSITY),
                PathTarget.Overview(WorkspaceSection.Notes, UNIVERSITY, "thesis"),
            ),
            inProject.map { it.target },
        )
        assertEquals("book", inProject.last().icon)
        // Loose, what is in no project, is a folder of its own, whatever project is passed
        val inbox = crumbs(WorkspaceSection.Tasks, university, thesis, loose = true).last()
        assertEquals(CrumbKind.Loose to PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY, NO_PROJECT), inbox.kind to inbox.target)
    }

    @Test fun goToFolderOffersEveryFolderAndFocusAndTimelineHaveNone() {
        val paths = folderPaths(folders).map { it.written }
        assertEquals(listOf("~/", "~/spaces/", "~/tasks/"), paths.take(3))
        assertTrue("~/tasks/University/Thesis/" in paths)
        assertTrue("~/notes/Personal/Loose/" in paths)
        // free, for now: every space, so no folders in them
        assertTrue("~/focus/" in paths && "~/timeline/" in paths)
        assertTrue(paths.none { it.startsWith("~/focus/") && it != "~/focus/" })
        assertTrue(paths.none { it.startsWith("~/timeline/") && it != "~/timeline/" })
        assertEquals(listOf("focus"), crumbs(WorkspaceSection.Focus, university, thesis).map { it.label })
        assertEquals(paths.distinct(), paths)
    }

    @Test fun aFolderIsFoundByItsPathOrByWordsOfIt() {
        val all = folderPaths(folders)
        // as typed in the path bar, with ~ and slashes, case ignored; the shallower first
        assertEquals("~/tasks/University/", all.matching("~/tasks/uni").first().written)
        assertEquals(PathTarget.Overview(WorkspaceSection.Notes, UNIVERSITY, "thesis"), all.matching("thesis notes").single().target)
        // what the query starts comes before what only contains it
        assertEquals("~/spaces/", all.matching("spa").first().written)
        assertEquals(all, all.matching("  ~/ "))
        assertTrue(all.matching("nothing like it").isEmpty())
    }

    @Test fun anOverviewShowsTheSpacesThenTheInboxAndProjectsOfOne() {
        val spaces = overviewFolders(WorkspaceSection.Tasks, folders, null, null)
        assertEquals(listOf("University" to "4 open tasks", "Personal" to "1 open task"), spaces.map { it.name to it.detail })
        assertEquals(PathTarget.Overview(WorkspaceSection.Tasks, PERSONAL), spaces[1].target)
        // in a space, Notes counts notes; the project shown is chosen, and leads back to the whole space
        val inside = overviewFolders(WorkspaceSection.Notes, folders, UNIVERSITY, "thesis")
        assertEquals(listOf("Loose" to "1 note", "Thesis" to "1 note"), inside.map { it.name to it.detail })
        assertEquals(listOf(false, true), inside.map { it.selected })
        assertEquals(PathTarget.Overview(WorkspaceSection.Notes, UNIVERSITY), inside[1].target)
        assertEquals(PathTarget.Overview(WorkspaceSection.Notes, UNIVERSITY, NO_PROJECT), inside[0].target)
        // Focus and Timeline have no folders inside a space
        assertTrue(overviewFolders(WorkspaceSection.Focus, folders, UNIVERSITY, null).isEmpty())
    }
}
