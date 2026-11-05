package com.gabriele.pallino.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.data.settings.QuickToggleOrder
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.capture.AddMode
import com.gabriele.pallino.ui.capture.quickToggleIcon
import com.gabriele.pallino.ui.capture.quickToggleLabel
import com.gabriele.pallino.ui.capture.quickToggleModes
import com.gabriele.pallino.ui.theme.Ink

/** Whether [t] shows at all, with the switches of Quick toggles: Project and Style are "under the text", the rest shortcuts. */
private fun shown(t: QuickToggle, underText: Boolean, shortcuts: Boolean) =
    if (t == QuickToggle.Project || t == QuickToggle.Style) underText else shortcuts

/** The row always shown on Add in [mode]: the first two toggles it has, in [order]. */
internal fun firstRow(order: QuickToggleOrder, mode: AddMode, underText: Boolean = true, shortcuts: Boolean = true): List<QuickToggle> =
    order.normalized().order.filter { mode in quickToggleModes(it) && shown(it, underText, shortcuts) }.take(2)

/** What the Profile row says: the first toggles, in their order. */
internal fun quickToggleOrderSummary(order: QuickToggleOrder): String =
    order.normalized().order.take(3).joinToString(", ") { quickToggleLabel(it) } + "…"

/**
 * The order of the quick toggles on Add, moved with the arrows as the navigation bar's tabs are. In each mode the first
 * two it has make the row always shown (the preview says which); the others come up when that row is pulled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickToggleOrderSheet(
    order: QuickToggleOrder, underText: Boolean, shortcuts: Boolean, onChange: (QuickToggleOrder) -> Unit, onDismiss: () -> Unit,
) {
    val toggles = order.normalized().order
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 680.dp).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quick toggle order", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onChange(QuickToggleOrder()) }) { Text("Reset", color = Ink.Text) }
            }
            // the row each mode always shows, as the order stands
            Column(
                Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AddMode.entries.forEach { mode ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(mode.name, color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
                        Text(
                            firstRow(order, mode, underText, shortcuts).joinToString(" · ") { quickToggleLabel(it) }.ifEmpty { "None" },
                            color = Ink.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                toggles.forEachIndexed { index, t ->
                    val on = shown(t, underText, shortcuts)
                    val name = quickToggleLabel(t)
                    Row(
                        Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(quickToggleIcon(t), null, tint = if (on) Ink.Text else Ink.Faint, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = if (on) Ink.Text else Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                if (on) AddMode.entries.filter { it in quickToggleModes(t) }.joinToString(" · ") { it.name } else "Off",
                                color = Ink.Faint, fontSize = 11.sp,
                            )
                        }
                        IconButton(onClick = { onChange(order.move(t, -1)) }, enabled = index > 0) {
                            Icon(AppIcons.ChevronUp, "Move $name up", tint = if (index > 0) Ink.Text else Ink.Handle)
                        }
                        IconButton(onClick = { onChange(order.move(t, 1)) }, enabled = index < toggles.lastIndex) {
                            Icon(AppIcons.ChevronDown, "Move $name down", tint = if (index < toggles.lastIndex) Ink.Text else Ink.Handle)
                        }
                    }
                }
            }
            Pill(onClick = onDismiss, background = Ink.Accent, height = 48.dp, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                Text("Done", color = Ink.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
