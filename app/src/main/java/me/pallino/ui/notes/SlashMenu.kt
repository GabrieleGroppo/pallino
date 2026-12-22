package me.pallino.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.NOTE_DATE_SHORTCUTS
import me.pallino.logic.notes.SlashBlock
import me.pallino.logic.notes.insertAt
import me.pallino.logic.notes.slashAt
import me.pallino.logic.notes.slashChoices
import me.pallino.logic.notes.slashDone
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalClock
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Ink
import java.time.LocalDateTime

/** What "/" offers besides the blocks: [names] are the other words it is found by. The "/" goes, then it is [run]. */
internal class SlashAction(val label: String, val icon: ImageVector, val names: String, val run: () -> Unit)

private class SlashRow(val label: String, val icon: ImageVector, val hint: String?, val names: String, val run: () -> Unit)

private val SlashBlock.icon: ImageVector
    get() = when (this) {
        SlashBlock.Text -> AppIcons.NoteDoc
        SlashBlock.H1, SlashBlock.H2, SlashBlock.H3 -> AppIcons.Heading
        SlashBlock.Todo -> AppIcons.Checkbox
        SlashBlock.Bullet -> AppIcons.Bullets
        SlashBlock.Number -> AppIcons.Numbers
        SlashBlock.Formula -> AppIcons.Formula
        SlashBlock.Code -> AppIcons.CodeBlock
        SlashBlock.Table -> AppIcons.Table
        SlashBlock.Callout -> AppIcons.Info
        SlashBlock.Quote -> AppIcons.Quote
        SlashBlock.Rule -> AppIcons.Rule
    }

/**
 * The list "/" opens over the bar while a note is written, as on the web: the blocks the line can become, today's date,
 * and the page's own [actions]; what is written after the "/" filters it. Nothing when the cursor isn't after one, or
 * nothing is found. [onChange] takes the text a choice leaves.
 */
@Composable
internal fun SlashMenu(value: TextFieldValue, actions: List<SlashAction>, onChange: (TextFieldValue) -> Unit) {
    if (!value.selection.collapsed) return
    val at = value.selection.start
    val typed = remember(value.text, at) { slashAt(value.text, at) } ?: return
    val clock = LocalClock.current
    fun insert(words: String) {
        val e = insertAt(value.text, typed.start, at, words)
        onChange(TextFieldValue(e.text, TextRange(e.cursor)))
    }
    val rows = SlashBlock.entries.map { b ->
        SlashRow(b.label, b.icon, b.hint, b.names) {
            val done = slashDone(value.text, typed, at, b.command)
            onChange(TextFieldValue(done.text, TextRange(done.start, done.end)))
        }
    } + SlashRow("Date", AppIcons.CalSmall, "@date", "today data oggi") { insert(LocalDateTime.now(clock).format(NOTE_DATE_SHORTCUTS.getValue("date"))) } +
        actions.map { a -> SlashRow(a.label, a.icon, null, a.names) { insert(""); a.run() } }
    val shown = slashChoices(rows, typed.query, { it.label }, { it.names })
    if (shown.isEmpty()) return
    // from its first choice again as what is written changes
    key(typed.query) {
        Surface(shape = RoundedCornerShape(16.dp), color = Ink.Elevated, shadowElevation = 6.dp) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 232.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)
                    .semantics { contentDescription = "Blocks" },
            ) {
                shown.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = r.run).heightIn(min = 48.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(r.icon, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
                        Text(r.label, color = Ink.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        r.hint?.let { Text(it, color = Ink.Faint, fontSize = 13.sp, fontFamily = CodeFamily) }
                    }
                }
            }
        }
    }
}
