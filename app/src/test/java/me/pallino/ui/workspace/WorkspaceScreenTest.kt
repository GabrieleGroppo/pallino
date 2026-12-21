package me.pallino.ui.workspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import me.pallino.data.NavigationPreferences
import me.pallino.data.PERSONAL
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.ui.common.LocalPageGestures
import me.pallino.ui.common.PageGestures
import me.pallino.data.Task
import me.pallino.data.UNIVERSITY
import me.pallino.data.tid
import me.pallino.logic.NO_PROJECT
import me.pallino.ui.home.HomeAction
import me.pallino.ui.home.HomeScreen
import me.pallino.ui.home.HomeUiState
import me.pallino.ui.menu.MenuCount
import me.pallino.ui.menu.MenuProject
import me.pallino.ui.menu.MenuSpace
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.spaces.SpacesScreen
import me.pallino.ui.theme.PallinoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class WorkspaceScreenTest {
    @get:Rule val rule = createComposeRule()

    private val university = Space("University", id = UNIVERSITY)
    private val personal = Space("Personal", 1, id = PERSONAL)
    private val thesis = Project(ProjectId("thesis"), UNIVERSITY, "Thesis")
    private val folders = SideMenuUiState(
        isLoading = false,
        all = MenuCount(5, 3),
        spaces = listOf(
            MenuSpace(university, MenuCount(4, 2), inbox = MenuCount(1, 1), projects = listOf(MenuProject(thesis, MenuCount(3, 1)))),
            MenuSpace(personal, MenuCount(1, 1), inbox = MenuCount(1, 1), projects = emptyList()),
        ),
        initials = "AL",
    )
    private val went = mutableListOf<PathTarget>()
    private val done = mutableListOf<String>()
    private val workspace = Workspace(folders, { went += it }, { done += "search" }, { done += "add" }, { done += "profile" })

    private fun hasCustomAction(label: String) = SemanticsMatcher("custom action $label") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == label }
    }

    @Test fun eachFolderOfThePathIsATapAwayAndGoToFolderFindsAnother() {
        rule.setContent { PallinoTheme { PathBar(workspace, crumbs(WorkspaceSection.Tasks, university, thesis)) } }
        rule.onNodeWithText("tasks").performClick()
        rule.onNodeWithText("University").performClick()
        rule.onNodeWithContentDescription("Home").performClick()
        // the last folder is the page itself
        rule.onNodeWithText("Thesis").assertHasNoClickAction()
        assertEquals(
            listOf(PathTarget.Overview(WorkspaceSection.Tasks), PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY), PathTarget.Home),
            went,
        )
        rule.onNodeWithContentDescription("Profile").performClick()
        assertEquals(listOf("profile"), done)

        went.clear()
        rule.onNodeWithContentDescription("Go to folder").performClick()
        rule.onNodeWithContentDescription("Folder path").performTextInput("pers loose")
        rule.onAllNodesWithText("~/tasks/Personal/Loose/").onFirst().performClick()
        assertEquals(listOf(PathTarget.Overview(WorkspaceSection.Tasks, PERSONAL, NO_PROJECT)), went)
    }

    @Test fun aSpaceIsMovedByItsHandleOrByAScreenReadersActions() {
        val moves = mutableListOf<Pair<Int, Int>>()
        rule.setContent {
            PallinoTheme { SpacesScreen(workspace, NavigationPreferences(), {}, { a, b -> moves += a to b }, {}, {}) }
        }
        val first = rule.onNode(hasCustomAction("Move down") and !hasCustomAction("Move up")).fetchSemanticsNode()
        rule.runOnIdle { first.config[SemanticsActions.CustomActions].first { it.label == "Move down" }.action() }
        assertEquals(listOf(0 to 1), moves)
        moves.clear()
        // dragged down past the space below
        rule.onNodeWithContentDescription("Drag University to move it").performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, 25f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(0 to 1), moves)
        // a tap opens the space in Tasks
        rule.onNodeWithText("Personal", substring = true).performClick()
        assertEquals(listOf<PathTarget>(PathTarget.Overview(WorkspaceSection.Tasks, PERSONAL)), went)
    }

    @Test fun aDraggedSpaceGoesPastOthersInOneGestureWithThePageHeldAndCanBeDraggedAgain() {
        val rotaract = Space("Rotaract", 2, id = SpaceId("rotaract"))
        var spaces by mutableStateOf(listOf(university, personal, rotaract))
        val moves = mutableListOf<Pair<Int, Int>>()
        val gestures = PageGestures()
        rule.setContent {
            val shown = Workspace(SideMenuUiState(isLoading = false, spaces = spaces.map { MenuSpace(it, MenuCount(1, 1), MenuCount(1, 1), emptyList()) }), {}, {}, {}, {})
            CompositionLocalProvider(LocalPageGestures provides gestures) {
                PallinoTheme {
                    SpacesScreen(shown, NavigationPreferences(), {}, { a, b -> moves += a to b; spaces = spaces.toMutableList().apply { add(b, removeAt(a)) } }, {}, {})
                }
            }
        }
        val handle = rule.onNodeWithContentDescription("Drag University to move it")
        val step = rule.onNodeWithContentDescription("Drag Personal to move it").fetchSemanticsNode().boundsInRoot.top - handle.fetchSemanticsNode().boundsInRoot.top
        fun drag(by: Float) {
            handle.performTouchInput { down(center) }
            // in the coordinates of the screen: the handle follows the finger
            repeat(20) {
                handle.performTouchInput { moveBy(Offset(0f, by / 20)) }
                rule.waitForIdle()
            }
            assertTrue(gestures.held)
            handle.performTouchInput { up() }
            rule.waitForIdle()
            assertFalse(gestures.held)
        }
        drag(step * 2 + 20)
        assertEquals(listOf(0 to 2), moves)
        drag(-step - 20)
        assertEquals(listOf(0 to 2, 2 to 1), moves)
        assertEquals(listOf(personal, university, rotaract), spaces)
    }

    @Test fun homeHasTheFoldersTodayAndTheLatestNotes() {
        val toggled = mutableListOf<HomeAction>()
        val day = LocalDate.of(2026, 11, 4)
        val state = HomeUiState(
            isLoading = false, today = day, todayTasks = listOf(Task(tid(1), UNIVERSITY, "Submit the assignment", day = day, time = "9:00 PM")),
            todayCount = 1, spaces = listOf(university, personal),
        )
        rule.setContent { PallinoTheme { HomeScreen(state, toggled::add, workspace, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Folder Spaces, 2 spaces").performClick()
        rule.onNodeWithContentDescription("Folder Tasks, 5 open tasks").performClick()
        rule.onNodeWithText("Open Notes").performClick()
        assertEquals(
            listOf(PathTarget.Spaces, PathTarget.Overview(WorkspaceSection.Tasks), PathTarget.Overview(WorkspaceSection.Notes)),
            went,
        )
        rule.onNodeWithContentDescription("Complete: Submit the assignment").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.Toggled(tid(1))), toggled)
        rule.onNodeWithContentDescription("Add").performClick()
        assertEquals(listOf("add"), done)
    }
}
