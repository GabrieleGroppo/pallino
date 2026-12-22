package me.pallino.ui.notes

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextRange
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.TestData
import me.pallino.logic.notes.SlashBlock
import me.pallino.logic.notes.slashChosen
import me.pallino.logic.notes.taskRefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** "/" on the note's page: the web's note-typing.spec.ts and note-writing.spec.ts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SlashScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aSlashListsTheBlocksAndWhatFollowsNarrowsThem() {
        val page = NotePage(rule, "")
        page.type("/")
        assertTrue(page.has("Blocks") && page.has("Heading 1") && page.has("Attach task"))
        page.type("tit")
        assertTrue(page.has("Heading 1"))
        assertFalse(page.has("Quote"))
        page.press(Key.DirectionDown).type("\n")
        assertEquals("## ", page.text)
        assertFalse(page.has("Blocks"))
        page.undo()
        assertEquals("/tit", page.text)
    }

    @Test fun aSlashInAWordOrInCodeOrLeftIsOnlyASlash() {
        val page = NotePage(rule, "")
        page.type("and/")
        assertFalse(page.has("Blocks"))
        page.type(" /")
        assertTrue(page.has("Blocks"))
        page.press(Key.Escape)
        assertFalse(page.has("Blocks"))
        page.type("t")
        assertFalse(page.has("Blocks"))
        page.type(" /zzz")
        assertFalse(page.has("Blocks"))
        page.type("\n`/")
        assertFalse(page.has("Blocks"))
        // the cursor put after one that was there already opens nothing
        page.type("\n/").cursor(0).cursor(page.text.length)
        assertFalse(page.has("Blocks"))
    }

    @Test fun anActionOfTheListTakesWhatWasTypedAway() {
        val page = NotePage(rule, "")
        page.type("Buy it /date").choose("Date")
        assertEquals("Buy it ${LocalDate.now()}", page.text)
        page.undo()
        assertEquals("Buy it /date", page.text)
        page.type(" /new").choose("New task")
        assertEquals("Buy it /date ", page.text)
        assertEquals(page.text.length, page.newTaskAt)
    }

    @Test fun attachTaskOffersTheOpenTasksOfTheNotesPlace() {
        val data = TestData()
        val here = data.store.spaces.first().id
        val work = data.store.addSpace("Work", 1)
        val thesis = data.store.addProject(here, "Thesis")
        fun task(title: String, space: SpaceId = here, project: ProjectId? = null, done: Boolean = false) =
            data.store.addTask(Task(TaskId.new(), space, title, projectId = project, done = done))
        val milk = task("Buy milk")
        task("Bread", done = true)
        task("Report", space = work)
        task("Chapter one", project = thesis.id)
        val page = NotePage(rule, "", data)
        page.type("First /att").choose("Attach task")
        assertTrue(page.has("Buy milk"))
        assertFalse(page.has("Bread") || page.has("Report") || page.has("Chapter one"))
        rule.onNodeWithText("Buy milk").performClick()
        rule.waitForIdle()
        assertEquals(listOf(milk.id), taskRefs(page.text).map { it.id })
    }

    /** Each block, after what a line can have before it, is one step that keeps the words. */
    @Test fun everyBlockAfterAnythingIsOneStepThatKeepsTheWords() {
        val page = NotePage(rule, "")
        listOf("", "Some words ", "- item ", "- [ ] ", "> quoted ", "# Title ", "First\nSecond ").forEach { before ->
            SlashBlock.entries.forEach { block ->
                page.replace(before)
                page.type("/").choose(block.label)
                val made = slashChosen("$before/", before.length, before.length + 1, block.command)
                val why = "${block.label} after “$before”"
                assertEquals(why, made.text, page.text)
                Regex("[A-Za-z]+").findAll(before).forEach { assertTrue(why, it.value in page.text) }
                if (block != SlashBlock.Table) assertEquals(why, TextRange(made.start, made.end), page.selection)
                assertEquals(why, if (block == SlashBlock.Table) "Header, column 1" else "Note Markdown", page.writtenIn)
                page.press(Key.Z, with = Key.CtrlLeft)
                assertEquals(why, "$before/", page.text)
            }
        }
    }
}
