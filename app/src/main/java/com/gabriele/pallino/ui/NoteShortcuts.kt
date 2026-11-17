package com.gabriele.pallino.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.notes.NOTE_DATE_SHORTCUTS
import com.gabriele.pallino.logic.notes.fillTemplateDates
import java.time.LocalDateTime
import java.util.Locale

private val shortcutToken = Regex("(?:^|(?<=\\s))@([\\p{L}\\p{N}_-]*)$")
private val dateShortcuts = NOTE_DATE_SHORTCUTS

/** A template's title is its reusable shortcut; the note body is inserted without its title. */
internal fun templateShortcut(title: String): String = title.trim().lowercase(Locale.ROOT)
    .replace(Regex("[^\\p{L}\\p{N}_-]+"), "-").trim('-')

@Composable
internal fun NoteShortcuts(value: TextFieldValue, templates: List<Note> = emptyList(), spaces: List<Space> = emptyList(), onChange: (TextFieldValue) -> Unit) {
    if (!value.selection.collapsed) return
    val cursor = value.selection.start
    val match = shortcutToken.find(value.text.substring(0, cursor)) ?: return
    val part = match.groupValues[1]
    val dates = dateShortcuts.filterKeys { it.startsWith(part, ignoreCase = true) }
    val snippets = templates.filter { it.isTemplate && it.body.isNotBlank() }
        .map { templateShortcut(it.title) to it }
        .filter { (name, _) -> name.isNotEmpty() && name !in dateShortcuts && name.startsWith(part, ignoreCase = true) }
    if (dates.isEmpty() && snippets.isEmpty()) return
    fun insert(content: String) {
        val start = match.range.first
        val text = value.text.replaceRange(start, cursor, content)
        onChange(TextFieldValue(text, TextRange(start + content.length)))
    }
    val clock = LocalClock.current
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        dates.forEach { (name, formatter) ->
            TextButton(onClick = { insert(LocalDateTime.now(clock).format(formatter)) }) { Text("@$name") }
        }
        snippets.forEach { (name, note) ->
            val space = if (snippets.count { it.first == name } > 1) spaces.firstOrNull { it.id == note.space }?.name?.let { " · $it" }.orEmpty() else ""
            // the template's "@date" and "@datetime" become today's
            TextButton(onClick = { insert(fillTemplateDates(note.body, LocalDateTime.now(clock))) }) { Text("@$name · ${note.title}$space") }
        }
    }
}
