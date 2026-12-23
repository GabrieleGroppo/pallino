package me.pallino.ui.workspace

import androidx.compose.ui.test.assertIsNotFocused
import me.pallino.ui.hasClickLabel
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import me.pallino.data.NavigationPreferences
import me.pallino.data.NoteId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.PERSONAL
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.ui.common.pullDown
import me.pallino.data.Task
import me.pallino.data.UNIVERSITY
import me.pallino.data.settings.HomeSection
import me.pallino.data.settings.HomeShortcut
import me.pallino.data.tid
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.Bucket
import me.pallino.logic.FocusContext
import me.pallino.logic.Ranked
import me.pallino.ui.focus.FocusUiState
import me.pallino.ui.home.HomeAction
import me.pallino.ui.home.HomeScreen
import me.pallino.ui.home.HomeTasks
import me.pallino.ui.home.HomeUiState
import me.pallino.ui.home.shortcutChoices
import me.pallino.ui.menu.MenuCount
import me.pallino.ui.menu.MenuProject
import me.pallino.ui.menu.MenuSpace
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.spaces.SpacesScreen
import me.pallino.ui.theme.PallinoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
    private val workspace = Workspace(folders, { went += it }, { done += "add" }, { done += "profile" })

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
        // the path has the room to itself: Profile is on Home, and a folder too
        rule.onAllNodesWithContentDescription("Profile").assertCountEquals(0)

        went.clear()
        // the page's own folder is the field itself: another can be gone to
        rule.onNode(hasClickLabel("Go to folder")).performClick()
        // the keyboard waits for a tap on the field: the tiles and the folders have the room
        rule.onNodeWithContentDescription("Folder path").assertIsNotFocused()
        rule.onAllNodesWithContentDescription("~/notes/University/").assertCountEquals(0)
        // unless they are what is typed
        rule.onNodeWithContentDescription("Folder path").performTextInput("notes thesis")
        rule.onNodeWithContentDescription("~/notes/University/Thesis/").assertExists()
        rule.onNodeWithContentDescription("Folder path").performTextReplacement("pers loose")
        rule.onAllNodesWithText("Your folders").assertCountEquals(1)
        rule.onAllNodesWithText("Pallino").assertCountEquals(0) // none of its places is called that
        rule.onNodeWithContentDescription("~/tasks/Personal/Loose/").performClick()
        assertEquals(listOf<PathTarget>(PathTarget.Overview(WorkspaceSection.Tasks, PERSONAL, NO_PROJECT)), went)
    }

    @Test fun aSpaceIsMovedByItsHandleOrByAScreenReadersActions() {
        val moves = mutableListOf<Pair<Int, Int>>()
        val opened = mutableListOf<SpaceId>()
        rule.setContent {
            PallinoTheme { SpacesScreen(workspace, NavigationPreferences(), {}, { a, b -> moves += a to b }, { opened += it }, {}) }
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
        // a tap opens the space's own page
        rule.onNodeWithText("Personal", substring = true).performClick()
        assertEquals(listOf(PERSONAL), opened)
    }

    @Test fun aDraggedSpaceGoesPastOthersInOneGestureWithoutPullingThePageDownAndCanBeDraggedAgain() {
        val rotaract = Space("Rotaract", 2, id = SpaceId("rotaract"))
        var spaces by mutableStateOf(listOf(university, personal, rotaract))
        val moves = mutableListOf<Pair<Int, Int>>()
        var pulled = 0
        rule.setContent {
            val shown = Workspace(SideMenuUiState(isLoading = false, spaces = spaces.map { MenuSpace(it, MenuCount(1, 1), MenuCount(1, 1), emptyList()) }), {}, {}, {})
            PallinoTheme {
                // as in the app, where a pull down on the page opens Search
                Box(Modifier.pullDown(enabled = true) { pulled++ }) {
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
            handle.performTouchInput { up() }
            rule.waitForIdle()
        }
        drag(step * 2 + 20)
        assertEquals(listOf(0 to 2), moves)
        drag(-step - 20)
        assertEquals(listOf(0 to 2, 2 to 1), moves)
        assertEquals(listOf(personal, university, rotaract), spaces)
        assertEquals(0, pulled)
    }

    @Test fun homeHasWhatTheUserWantsToSee() {
        val toggled = mutableListOf<HomeAction>()
        val day = LocalDate.of(2026, 11, 4)
        val state = HomeUiState(
            isLoading = false, today = day, sections = listOf(HomeSection.Today, HomeSection.Overdue),
            overdue = HomeTasks(listOf(Task(tid(2), UNIVERSITY, "Return the books", day = day.minusDays(2))), 1),
            due = HomeTasks(listOf(Task(tid(1), UNIVERSITY, "Submit the assignment", day = day, time = "9:00 PM")), 1),
            next = HomeTasks(listOf(Task(tid(3), UNIVERSITY, "Not wanted here", day = day.plusDays(1))), 1), spaces = listOf(university, personal),
        )
        val all = mutableListOf<HomeSection>()
        rule.setContent { PallinoTheme { HomeScreen(state, toggled::add, workspace, {}, {}, {}, onSeeAll = all::add) } }
        rule.onNodeWithText("Mon 2 Nov").assertExists() // since when it is overdue
        rule.onAllNodesWithText("Not wanted here").assertCountEquals(0)
        rule.onAllNodesWithText("Recent notes").assertCountEquals(0)
        // in the order chosen, each title leading to all there is
        val today = rule.onNode(hasClickLabel("See all") and hasText("Today")).fetchSemanticsNode().boundsInRoot.top
        assertTrue(today < rule.onNode(hasClickLabel("See all") and hasText("Overdue")).fetchSemanticsNode().boundsInRoot.top)
        rule.onNode(hasClickLabel("See all") and hasText("Overdue")).performClick()
        assertEquals(listOf(HomeSection.Overdue), all)
        rule.onNodeWithContentDescription("Complete: Submit the assignment").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.Toggled(tid(1))), toggled)
        rule.onNodeWithContentDescription("Add").performClick()
        rule.onNodeWithContentDescription("Profile").performClick()
        assertEquals(listOf("add", "profile"), done)
        toggled.clear()
        rule.onNodeWithText("Choose what to show").performClick()
        rule.onNodeWithText("Recent notes").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.SectionShown(HomeSection.Recent, true)), toggled)
        // those shown can change places
        toggled.clear()
        rule.onNodeWithContentDescription("Drag Today to move it").performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, 10f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf<HomeAction>(HomeAction.SectionMoved(0, 1)), toggled)
    }

    @Test fun homeOpensItsShortcutsAndTheyAreChosenByName() {
        val done = mutableListOf<HomeAction>()
        val opened = mutableListOf<NoteId>()
        val notes = listOf("Reading list", "Packing list").mapIndexed { i, t -> NoteHeader(NoteId("n$i"), UNIVERSITY, t) }
        val choices = shortcutChoices(listOf(university, personal), listOf(thesis), notes)
        var state by mutableStateOf(HomeUiState(isLoading = false, today = LocalDate.of(2026, 11, 4), sections = listOf(HomeSection.Shortcuts), choices = choices))
        rule.setContent { PallinoTheme { HomeScreen(state, done::add, workspace, {}, {}, opened::add) } }
        // none yet: the title adds one
        rule.onNode(hasClickLabel("Add shortcuts")).performClick()
        rule.onNodeWithContentDescription("Note or folder").assertIsNotFocused()
        rule.onNodeWithContentDescription("Note or folder").performTextInput("thesis")
        rule.onNodeWithContentDescription("Thesis, tasks/University").performClick()
        val folder = HomeShortcut.Project(ProjectId("thesis"), notes = false)
        assertEquals(listOf<HomeAction>(HomeAction.ShortcutKept(folder, true)), done)
        rule.onNodeWithContentDescription("Note or folder").performTextReplacement("")
        state = state.copy(shortcuts = listOf(choices.first { it.shortcut == folder }, choices.first()))
        rule.waitForIdle()
        done.clear()
        rule.onNodeWithContentDescription("Remove Reading list").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.ShortcutKept(HomeShortcut.Note(NoteId("n0")), false)), done)
        rule.runOnIdle { state = state.copy(choices = emptyList()) }
        // on the page, one tap away
        rule.onNode(hasContentDescription("Thesis, tasks/University") and hasClickAction()).performClick()
        val opens = PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY, "thesis")
        assertEquals(listOf<PathTarget>(opens), went)
        assertEquals(HomeAction.FolderAsked(opens), done.last())
        rule.onNode(hasContentDescription("Reading list, notes/University/Loose") and hasClickAction()).performClick()
        assertEquals(listOf(NoteId("n0")), opened)
    }

    @Test fun homeCanHaveFocussRankingAndPallinosReview() {
        val now = LocalDate.of(2026, 11, 4).atTime(12, 0)
        val task = Task(tid(1), UNIVERSITY, "Submit the assignment", prio = 1, day = now.toLocalDate().minusDays(2))
        val focus = FocusUiState(
            isLoading = false, spaces = listOf(university), ranked = listOf(Ranked(task, 9, listOf("Overdue"), Bucket.Now)),
            todayQueue = listOf(Ranked(task, 9, listOf("Overdue"), Bucket.Now)), context = FocusContext(now = now),
        )
        var reviews = 0
        val state = HomeUiState(isLoading = false, today = LocalDate.of(2026, 11, 4), sections = listOf(HomeSection.Pallino, HomeSection.Focus), spaces = listOf(university))
        val all = mutableListOf<HomeSection>()
        rule.setContent { PallinoTheme { HomeScreen(state, {}, workspace, {}, {}, {}, focus, { reviews++ }, all::add) } }
        rule.onNodeWithText("Submit the assignment").assertExists()
        // why it is first, in icons: where, how urgent and since when; the words are on its page
        rule.onNodeWithContentDescription("University").assertExists()
        rule.onNodeWithText("Mon 2 Nov").assertExists()
        rule.onAllNodesWithText("Overdue").assertCountEquals(0)
        rule.onNode(hasClickLabel("See all") and hasText("Focus")).performClick()
        assertEquals(listOf(HomeSection.Focus), all)
        rule.onNodeWithText("Review today").performClick()
        assertEquals(1, reviews)
    }

    // text as wide as on a phone: the default graphics have letters of a pixel
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aPathWithNoRoomHasIconsForTheFoldersBeforeThePagesOwnAndEachStillOpens() {
        val long = thesis.copy(name = "A thesis with quite a long name, longer than the screen")
        rule.setContent { PallinoTheme { PathBar(workspace, crumbs(WorkspaceSection.Tasks, university, long)) } }
        rule.onAllNodesWithText("tasks").assertCountEquals(0)
        rule.onAllNodesWithText("University").assertCountEquals(0)
        rule.onNodeWithText(long.name).assertExists()
        rule.onNodeWithContentDescription("tasks").performClick()
        rule.onNodeWithContentDescription("University").performClick()
        assertEquals(listOf<PathTarget>(PathTarget.Overview(WorkspaceSection.Tasks), PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY)), went)
    }
}
