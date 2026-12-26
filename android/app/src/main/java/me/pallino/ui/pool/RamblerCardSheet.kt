package me.pallino.ui.pool

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/**
 * A spoken task, opened to change it before it is added, as one is written: the line it could have been written in, its
 * description, all it can have ([TaskChips]) and its space. The keyboard waits for a tap, which says where the wrong word
 * is. However it is closed, what was changed is kept.
 */
@Composable
internal fun RamblerCardSheet(card: SpokenCard, draft: CardDraft, state: PoolUiState, onAction: (PoolAction) -> Unit) {
    val space = card.target.space
    // what is under a task goes where that does
    val under = card.task.parent != null
    var height by remember { mutableIntStateOf(0) }
    val keep = { onAction(PoolAction.SpokenKept) }
    PoolSheet("Close the task", keep) {
        Column(Modifier.weight(1f, fill = false).onSizeChanged { height = it.height }.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
            LineField(
                draft.line, { onAction(PoolAction.SpokenWritten(it)) }, keep, label = "The spoken task", hint = "What needs doing?", dayParts = draft.dayParts,
                modifier = Modifier.fillMaxWidth(), size = 20.sp, maxLines = 5,
            )
            DescriptionField(draft.desc, { onAction(PoolAction.SpokenDescribed(it)) }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        TaskChips(draft.after, if (under) emptyList() else state.allTags.filter { space.id in it.spaces }, space, { height }) { onAction(PoolAction.SpokenWritten(written(it))) }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.spaces.size > 1 && !under) SpaceChip(state.spaces, space) { onAction(PoolAction.SpokenSpacePicked(card.id, it)) }
            Spacer(Modifier.weight(1f))
            LineButton(AppIcons.Check, "Done", filled = true, onClick = keep)
        }
    }
}

@Composable
private fun DescriptionField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier) = BasicTextField(
    value, onChange, modifier.semantics { contentDescription = "Its description" },
    textStyle = TextStyle(color = Ink.Muted, fontSize = 16.sp, lineHeight = 23.sp), cursorBrush = SolidColor(Ink.Text), maxLines = 5,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    decorationBox = { inner ->
        Box {
            if (value.text.isEmpty()) Text("Description", color = Ink.Faint, fontSize = 16.sp, lineHeight = 23.sp)
            inner()
        }
    },
)
