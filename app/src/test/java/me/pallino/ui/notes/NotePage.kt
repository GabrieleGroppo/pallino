package me.pallino.ui.notes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TestData
import me.pallino.ui.CaptureScreen
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
import me.pallino.ui.capture.CaptureState
import me.pallino.ui.lockNote
import me.pallino.ui.startWriting
import org.junit.Assert.assertEquals

/**
 * A note's page open for writing with [body] in it, and the hand that writes there: what the web's tests of the editor
 * do with a browser (tests/note-writing.spec.ts, tables.spec.ts…). [focus]: the keyboard is in the text from the start.
 */
internal class NotePage(private val rule: ComposeContentTestRule, body: String, val data: TestData = TestData(), focus: Boolean = true) : NoteHand(rule) {
    val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Trip", body))

    /** The place of the text New task was asked at. */
    var newTaskAt: Int? = null

    /** What the page told, last. */
    val toaster = Toaster()

    init {
        // the app gives its tasks to the notes, as App does
        val tasks = NoteTasks(data.store.tasks.associateBy { it.id.value }, toggle = {}, open = {})
        rule.setContent {
            CompositionLocalProvider(LocalNoteTasks provides tasks) {
                NoteDetailScreen(data, note.id, toaster, onBack = {}, onNewTask = { _, at -> newTaskAt = at })
            }
        }
        rule.startWriting()
        rule.waitForIdle()
        if (focus) editor.requestFocus()
        rule.waitForIdle()
    }

    /** Written as Markdown, or rendered, from the note's menu; the keyboard in the text again. */
    fun markdownMode() = mode("Markdown")
    fun liveMode() = mode("Live")
    private fun mode(name: String) {
        val at = selection
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText(name).performClick()
        rule.waitForIdle()
        if (writtenIn == null) { editor.requestFocus(); cursor(at.start, at.end) }
    }

    /** The note's text is [written]: in the editor, and saved as the note is locked, without the room around it. */
    fun saved(written: String) {
        assertEquals(written, text)
        val expected = written.trim()
        rule.lockNote()
        runCatching { rule.waitUntil(2_000) { data.store.note(note.id)?.body == expected } }
        assertEquals(expected, data.store.note(note.id)?.body)
    }
}

/** Add open on a note, the keyboard in its text, and the hand that writes there. */
internal class AddNote(rule: ComposeContentTestRule, val data: TestData = TestData()) : NoteHand(rule) {
    val state = CaptureState().apply { isNote = true }

    init {
        rule.setContent { CaptureScreen(data, state, Toaster()) }
        rule.waitForIdle()
        editor.requestFocus()
        rule.waitForIdle()
    }
}

/** What a hand does in the text of a note, wherever it is written. */
@OptIn(ExperimentalTestApi::class)
internal abstract class NoteHand(private val rule: ComposeContentTestRule) {
    val editor: SemanticsNodeInteraction get() = rule.onNodeWithContentDescription("Note Markdown")

    /** The note's text as it is, and as it is drawn. */
    val text: String get() = editor.fetchSemanticsNode().config[SemanticsProperties.InputText].text
    val shown: String get() = editor.fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    val selection: TextRange get() = editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    /** What TalkBack calls the field with the keyboard: the note's text, or a table's cell. */
    val writtenIn: String?
        get() = rule.onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    private val focused get() = rule.onNode(isFocused() and hasSetTextAction())

    /** The cursor at place [at] of the text, or what is from there to [to] selected. */
    fun cursor(at: Int, to: Int = at) = apply { editor.performTextInputSelection(TextRange(at, to)); rule.waitForIdle() }
    fun cursorAfter(words: String) = apply { text.indexOf(words).let { check(it >= 0) { "no “$words”" }; cursor(it + words.length) } }

    /** [words] typed, a character at a time, where the keyboard is. */
    fun type(words: String) = apply {
        words.forEach { focused.performTextInput(it.toString()) }
        rule.waitForIdle()
    }

    /** [words] put in at once, as a paste is. */
    fun paste(words: String) = apply { focused.performTextInput(words); rule.waitForIdle() }

    /** The whole text taken by [words], the cursor at their end. */
    fun replace(words: String) = apply {
        editor.performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(words)) }
        rule.waitForIdle()
        if (writtenIn != "Note Markdown") editor.requestFocus()
        cursor(words.length)
    }

    fun press(key: Key, times: Int = 1, with: Key? = null) = apply {
        repeat(times) {
            focused.performKeyInput { if (with == null) pressKey(key) else withKeyDown(with) { pressKey(key) } }
            rule.waitForIdle()
        }
    }

    /** A tap on what is called [name], or says it. */
    fun tap(name: String) = apply {
        if (rule.onAllNodes(hasContentDescription(name)).fetchSemanticsNodes().isNotEmpty()) rule.onAllNodesWithContentDescription(name)[0].performClick()
        else rule.onAllNodesWithText(name)[0].performClick()
        rule.waitForIdle()
    }

    /** The block [name] chosen in the list that "/" opens. */
    fun choose(name: String) = apply {
        rule.onNode(hasText(name) and hasAnyAncestor(hasContentDescription("Blocks"))).performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** A button of the bar over the keyboard, that scrolls sideways, and a choice of the list it opens. */
    fun bar(button: String, choice: String? = null) = apply {
        rule.onNodeWithContentDescription(button).performScrollTo().performClick()
        rule.waitForIdle()
        if (choice != null) rule.onNodeWithText(choice).performClick()
        rule.waitForIdle()
    }

    fun undo() = bar("More formatting", "Undo")
    fun redo() = bar("More formatting", "Redo")

    fun has(name: String): Boolean =
        rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()
}
