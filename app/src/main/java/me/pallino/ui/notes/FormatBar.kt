package me.pallino.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import me.pallino.logic.notes.FormatBlock
import me.pallino.logic.notes.FormatCommand
import me.pallino.logic.notes.FormatMark
import me.pallino.logic.notes.FormatState
import me.pallino.logic.notes.LineKind
import me.pallino.logic.notes.NoteList
import me.pallino.ui.AppIcons
import me.pallino.ui.fadeScrollEdges
import me.pallino.ui.theme.Header
import me.pallino.ui.theme.Ink

/** The lists that open from the bar. */
private enum class FormatList { Heading, Lists, Tasks, Marks, More }

/** A choice in one of the bar's lists: [hint] is how it is written in Markdown. */
private class Choice(
    val label: String,
    val icon: ImageVector,
    val hint: String? = null,
    val on: Boolean = false,
    val enabled: Boolean = true,
    val divided: Boolean = false,
    val run: () -> Unit,
)

/**
 * The bar over the keyboard while a note is written: what Markdown would be written by hand, by a tap, as the web's bar
 * has it. The text keeps the focus and the keyboard stays up: the bar's buttons don't take it, and its lists open in a
 * popup that isn't focusable, as Add's do. What the cursor is in ([state]) is lit. It scrolls sideways when it doesn't
 * fit.
 */
@Composable
internal fun FormatBar(
    state: FormatState,
    h: Header,
    onCommand: (FormatCommand) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    /** A picture from the phone; null where there is none to add. */
    onPicture: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The list the cursor is in, when it has something to arrange, and Manage list, that opens it. */
    listHere: () -> NoteList? = { null },
    onManageList: ((NoteList) -> Unit)? = null,
    /** The text of a photo, where a note can have it; null where it can't. */
    onPhotoText: (() -> Unit)? = null,
    readingPhoto: Boolean = false,
    /** Buttons of the page before the formatting ones (Add's Project), as a group of their own. */
    leading: (@Composable RowScope.() -> Unit)? = null,
    /** The tags and the date, in More: they open their choices above the bar. */
    onTags: (() -> Unit)? = null,
    onDate: (() -> Unit)? = null,
    /** The templates, at the end of the bar ([templateOpen] while their choices are). */
    onTemplate: (() -> Unit)? = null,
    templateOpen: Boolean = false,
    /**
     * Tasks, a button of their own (none where a note's lines can't be tasks, a template): a new one for the note on Add
     * ([onNewTask]), one there is already ([onAttachTask]), the lines selected or the cursor's made tasks ([onTask]);
     * each written where the cursor is.
     */
    onTask: (() -> Unit)? = null,
    onNewTask: (() -> Unit)? = null,
    onAttachTask: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf<FormatList?>(null) }
    // not focusable, the lists don't get Back: it closes them here, before it leaves the note
    BackHandler(enabled = open != null) { open = null }
    fun run(command: FormatCommand): () -> Unit = {
        open = null
        onCommand(command)
    }
    val line = state.line
    fun mark(m: FormatMark) = m in state.marks
    fun choices(list: FormatList): List<Choice> = when (list) {
        FormatList.Heading -> listOf(
            Choice("Heading 1", AppIcons.Heading, "#", line == LineKind.H1, run = run(FormatCommand.Line(LineKind.H1))),
            Choice("Heading 2", AppIcons.Heading, "##", line == LineKind.H2, run = run(FormatCommand.Line(LineKind.H2))),
            Choice("Heading 3", AppIcons.Heading, "###", line == LineKind.H3, run = run(FormatCommand.Line(LineKind.H3))),
            Choice("Text", AppIcons.NoteDoc, on = line == LineKind.Text, run = run(FormatCommand.Line(LineKind.Text))),
        )
        FormatList.Lists -> listOf(
            Choice("To-do list", AppIcons.Checkbox, "- [ ]", line == LineKind.Todo, run = run(FormatCommand.Line(LineKind.Todo))),
            Choice("Bulleted list", AppIcons.Bullets, "-", line == LineKind.Bullet, run = run(FormatCommand.Line(LineKind.Bullet))),
            Choice("Numbered list", AppIcons.Numbers, "1.", line == LineKind.Number, run = run(FormatCommand.Line(LineKind.Number))),
        ) + listOfNotNull(
            // its items to tick and move, all unticked, the ticked at the bottom
            onManageList?.let { manage ->
                listHere()?.let { list -> Choice("Manage list", AppIcons.ListCheck, divided = true) { open = null; manage(list) } }
            },
        )
        // the note's tasks, blocks of their own: a new one on Add first, one there is already, lines made tasks
        FormatList.Tasks -> listOfNotNull(
            onNewTask?.let { new -> Choice("New task", AppIcons.Plus) { open = null; new() } },
            onAttachTask?.let { attach -> Choice("Attach task", AppIcons.Link) { open = null; attach() } },
            onTask?.let { task -> Choice("Make task", AppIcons.TaskCircle) { open = null; task() } },
        )
        FormatList.Marks -> listOf(
            Choice("Highlight", AppIcons.Highlighter, "==", mark(FormatMark.Highlight), run = run(FormatCommand.Mark(FormatMark.Highlight))),
            Choice("Underline", AppIcons.Underline, "_", mark(FormatMark.Underline), run = run(FormatCommand.Mark(FormatMark.Underline))),
            Choice("Strikethrough", AppIcons.Strike, "~~", mark(FormatMark.Strike), run = run(FormatCommand.Mark(FormatMark.Strike))),
            Choice("Code", AppIcons.Code, "`", mark(FormatMark.Code), run = run(FormatCommand.Mark(FormatMark.Code))),
        )
        FormatList.More -> listOf(
            Choice("Quote", AppIcons.Quote, ">", line == LineKind.Quote, run = run(FormatCommand.Line(LineKind.Quote))),
            Choice("Callout", AppIcons.Info, "> [!NOTE]", run = run(FormatCommand.Block(FormatBlock.Callout))),
            Choice("Code block", AppIcons.CodeBlock, "```", run = run(FormatCommand.Block(FormatBlock.Code))),
            Choice("Formula", AppIcons.Formula, "$$", run = run(FormatCommand.Block(FormatBlock.Formula))),
            Choice("Line", AppIcons.Rule, "---", run = run(FormatCommand.Block(FormatBlock.Rule))),
        ) + listOfNotNull(
            onTags?.let { tags -> Choice("Tags", AppIcons.Tag, divided = true) { open = null; tags() } },
            onDate?.let { date -> Choice("Date", AppIcons.CalSmall, divided = onTags == null) { open = null; date() } },
        ) + listOf(
            Choice("Undo", AppIcons.Undo, enabled = canUndo, divided = true) {
                open = null
                onUndo()
            },
            Choice("Redo", AppIcons.Redo, enabled = canRedo) {
                open = null
                onRedo()
            },
        )
    }
    val lit = mapOf(
        FormatList.Heading to (line == LineKind.H1 || line == LineKind.H2 || line == LineKind.H3),
        FormatList.Lists to (line == LineKind.Todo || line == LineKind.Bullet || line == LineKind.Number),
        FormatList.Tasks to false,
        FormatList.Marks to listOf(FormatMark.Highlight, FormatMark.Underline, FormatMark.Strike, FormatMark.Code).any(::mark),
        FormatList.More to (line == LineKind.Quote),
    )

    @Composable
    fun Many(list: FormatList, label: String, icon: ImageVector) = Box {
        BarButton(
            icon, label, h, on = lit.getValue(list), open = open == list, chevron = list != FormatList.More,
            onClick = { open = if (open == list) null else list },
        )
        DropdownMenu(
            expanded = open == list,
            onDismissRequest = { open = null },
            // a focusable popup would take the focus from the text, and the keyboard would go down with the bar on it
            properties = PopupProperties(focusable = false),
            shape = RoundedCornerShape(16.dp),
            containerColor = Ink.Elevated,
        ) {
            choices(list).forEach { c ->
                if (c.divided) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Ink.Line)
                ChoiceItem(c)
            }
        }
    }

    EditorBar(h, "Formatting", modifier) {
        leading?.let { Group(it) }
        Group {
            Many(FormatList.Heading, "Heading", AppIcons.Heading)
            Many(FormatList.Lists, "Lists", AppIcons.Bullets)
            if (onNewTask != null || onAttachTask != null || onTask != null) Many(FormatList.Tasks, "Tasks", AppIcons.TaskCircle)
            BarButton(AppIcons.Indent, "Indent", h, onClick = run(FormatCommand.Indent(more = true)))
            BarButton(AppIcons.Outdent, "Outdent", h, onClick = run(FormatCommand.Indent(more = false)))
        }
        Group {
            BarButton(AppIcons.Bold, "Bold", h, on = mark(FormatMark.Bold), onClick = run(FormatCommand.Mark(FormatMark.Bold)))
            BarButton(AppIcons.Italic, "Italic", h, on = mark(FormatMark.Italic), onClick = run(FormatCommand.Mark(FormatMark.Italic)))
            Many(FormatList.Marks, "Highlight and more", AppIcons.Highlighter)
        }
        Group {
            BarButton(AppIcons.Link, "Link", h, onClick = run(FormatCommand.Link))
            BarButton(AppIcons.Table, "Table", h, onClick = run(FormatCommand.Block(FormatBlock.Table)))
            if (onPicture != null) BarButton(AppIcons.Picture, "Add a picture", h) {
                open = null
                onPicture()
            }
            if (onPhotoText != null) Box(contentAlignment = Alignment.Center) {
                BarButton(AppIcons.PhotoText, if (readingPhoto) "Reading the photo…" else "Text from a photo", h, enabled = !readingPhoto) {
                    open = null
                    onPhotoText()
                }
                if (readingPhoto) CircularProgressIndicator(Modifier.size(24.dp), color = h.fg, strokeWidth = 2.dp)
            }
            Many(FormatList.More, "More formatting", AppIcons.More)
        }
        onTemplate?.let { template ->
            Group {
                BarButton(AppIcons.Template, "Template", h, open = templateOpen) {
                    open = null
                    template()
                }
            }
        }
    }
}

/**
 * A bar over the keyboard while something is written, as a note's: a pill of the space's fill with [Group]s of
 * [BarButton]s, that scrolls sideways when they don't fit. [label] is what TalkBack calls it.
 */
@Composable
internal fun EditorBar(h: Header, label: String, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Surface(modifier, shape = RoundedCornerShape(28.dp), color = h.fill, contentColor = h.fg) {
        Row(
            Modifier
                .fadeScrollEdges(scroll)
                .horizontalScroll(scroll)
                .padding(4.dp)
                .semantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Buttons of a bar that go together, closer to each other than to the next group. */
@Composable
internal fun Group(content: @Composable RowScope.() -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = content)

/**
 * A button of the bar: lit ([on], as the space's strong colour) when the cursor is in what it writes; [open] while its
 * list is, ringed so it shows when it is lit too; with a [chevron] when it opens one.
 */
@Composable
internal fun BarButton(
    icon: ImageVector,
    label: String,
    h: Header,
    on: Boolean = false,
    open: Boolean = false,
    chevron: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        color = when {
            on -> h.strong
            open -> h.fg.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        border = if (open) BorderStroke(2.dp, h.fg.copy(alpha = 0.6f)) else null,
        contentColor = if (on) h.onStrong else h.fg.copy(alpha = if (enabled) 1f else 0.4f),
        modifier = Modifier.semantics {
            contentDescription = label
            listOfNotNull("On".takeIf { on }, "Choices shown".takeIf { open }).takeIf { it.isNotEmpty() }?.let { stateDescription = it.joinToString(", ") }
        },
    ) {
        Row(
            Modifier.height(48.dp).widthIn(min = 48.dp).padding(start = if (chevron) 12.dp else 0.dp, end = if (chevron) 8.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(20.dp))
            if (chevron) Icon(AppIcons.ChevronDown, null, Modifier.size(14.dp).padding(top = 1.dp))
        }
    }
}

/** A choice in a list, as Add's menus have them: the one the cursor is in, bold and ticked; how it is written, faint. */
@Composable
private fun ChoiceItem(c: Choice) {
    DropdownMenuItem(
        text = { Text(c.label, color = if (c.enabled) Ink.Text else Ink.Faint, fontSize = 15.sp, fontWeight = if (c.on) FontWeight.Bold else null) },
        onClick = c.run,
        enabled = c.enabled,
        leadingIcon = { Icon(c.icon, null, tint = if (c.enabled) Ink.Muted else Ink.Faint, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (c.hint != null || c.on) ({
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                c.hint?.let { Text(it, color = Ink.Faint, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
                if (c.on) Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
            }
        }) else null,
    )
}
