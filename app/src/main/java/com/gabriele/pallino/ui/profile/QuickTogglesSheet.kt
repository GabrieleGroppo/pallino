package com.gabriele.pallino.ui.profile

import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Which quick toggles Add shows, from the bottom like the navigation bar's sheet: under the text (Project, a list's
 * style), the shortcuts next to them (date, priority, #tag…, the first row and the rest pulled up) and above the
 * keyboard, where a task has a bar of all of them that stays at the bottom with the keyboard down. All are on until
 * turned off here; Reset turns them on again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickTogglesSheet(
    underText: Boolean, shortcuts: Boolean, aboveKeyboard: Boolean,
    onChange: (underText: Boolean, shortcuts: Boolean, aboveKeyboard: Boolean) -> Unit, onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quick toggles on Add", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onChange(true, true, true) }) { Text("Reset", color = Ink.Text) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow(
                    "Under the text", "Project, for notes, and a list's style; for tasks too with the bar above the keyboard off.",
                    underText,
                ) { onChange(it, shortcuts, aboveKeyboard) }
                ToggleRow(
                    "Shortcuts", "Date, priority, reminder, #tag… next to Project: they write what you would type. Pull the tiles up for the others.",
                    shortcuts,
                ) { onChange(underText, it, aboveKeyboard) }
                ToggleRow(
                    "Above the keyboard",
                    "A task's Project and shortcuts in one bar, at the bottom and up with the keyboard, their choices right above it; a note's Project and a list's style and indent while you type. Suggestions for & show up anyway.",
                    aboveKeyboard,
                ) { onChange(underText, shortcuts, it) }
            }
            Pill(onClick = onDismiss, background = Ink.Accent, height = 48.dp, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                Text("Done", color = Ink.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(checked = on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent))
    }
}

/** What the Profile row says: which quick toggles are on ("Under the text, shortcuts and above the keyboard"). */
internal fun quickTogglesSummary(underText: Boolean, shortcuts: Boolean, aboveKeyboard: Boolean): String {
    val on = listOfNotNull("under the text".takeIf { underText }, "shortcuts".takeIf { shortcuts }, "above the keyboard".takeIf { aboveKeyboard })
    if (on.isEmpty()) return "Off"
    val said = if (on.size == 1) on[0] else on.dropLast(1).joinToString(", ") + " and " + on.last()
    return said.replaceFirstChar { it.uppercase() }
}
