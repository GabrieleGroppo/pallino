package me.pallino.ui.pool

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import me.pallino.data.settings.DayParts
import me.pallino.logic.add.TaskMark
import me.pallino.logic.pool.PoolLine
import me.pallino.ui.LocalClock
import me.pallino.ui.capture.taskTextMarks
import me.pallino.ui.theme.Ink
import java.time.LocalDateTime

/** A task written as one line, what is read in it coloured as it is typed. Enter is [onDone]. */
@Composable
internal fun LineField(
    value: TextFieldValue, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit, label: String, hint: String, dayParts: DayParts,
    modifier: Modifier = Modifier, size: TextUnit = 17.sp, maxLines: Int = 4,
    /** Of what is written only the project counts. */
    isNote: Boolean = false,
) {
    val clock = LocalClock.current
    val ink = Ink.Text
    val marks = remember(value.text, dayParts, ink, isNote) {
        taskTextMarks(PoolLine(value.text, LocalDateTime.now(clock), dayParts).marks.filter { (mark) -> !isNote || mark == TaskMark.Tag || mark == TaskMark.Project }, ink)
    }
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = label },
        textStyle = TextStyle(color = ink, fontSize = size, lineHeight = size * 1.4f),
        cursorBrush = SolidColor(ink), maxLines = maxLines,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        visualTransformation = remember(marks) {
            VisualTransformation { t ->
                val spans = marks.filter { it.range.last < t.length }.map { m -> AnnotatedString.Range(SpanStyle(color = m.colour, background = m.background), m.range.first, m.range.last + 1) }
                TransformedText(AnnotatedString(t.text, spans), OffsetMapping.Identity)
            }
        },
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.text.isEmpty()) Text(hint, color = Ink.Muted, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}
