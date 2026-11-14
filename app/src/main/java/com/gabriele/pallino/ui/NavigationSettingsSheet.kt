package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.NavDestination
import com.gabriele.pallino.data.NavigationPreferences

/** Presentation only: all normalization, movement and visibility rules live in NavigationPreferences. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NavigationSettingsSheet(
    preferences: NavigationPreferences, onChange: (NavigationPreferences) -> Unit, onDismiss: () -> Unit,
) {
    val configuration = preferences.normalized()
    val visible = configuration.visible
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().heightIn(max = 650.dp).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Navigation bar", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                // the order and the tabs shown; where Search is (Search at the top, in Profile) is a switch of its own
                TextButton(onClick = { onChange(NavigationPreferences(searchOnTop = preferences.searchOnTop)) }) { Text("Reset", color = Ink.Text) }
            }
            Text("Move tabs with the arrows and choose which to show. Keep at least 3 tabs; Add stays visible so creation and settings are always accessible.",
                color = Ink.Muted, fontSize = 14.sp)
            // A preview, deliberately without navigation actions while the user is editing the bar.
            Row(Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                visible.forEach { destination ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(navigationIcon(destination), null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                        Text(destination.label, color = Ink.Text, fontSize = 11.sp)
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                configuration.order.forEachIndexed { index, destination ->
                    val shown = destination in visible
                    // Search at the top of Add: no tab to show or hide here
                    val movedUp = destination == NavDestination.Search && configuration.searchMovedUp
                    Row(Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(navigationIcon(destination), null, tint = if (shown) Ink.Text else Ink.Faint, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(destination.label, color = if (shown) Ink.Text else Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            if (destination == NavDestination.Add) Text("Always shown", color = Ink.Faint, fontSize = 11.sp)
                            else if (movedUp) Text("At the top of Add", color = Ink.Faint, fontSize = 11.sp)
                            else if (!shown) Text("Hidden", color = Ink.Faint, fontSize = 11.sp)
                        }
                        IconButton(onClick = { onChange(configuration.move(destination, -1)) }, enabled = index > 0) {
                            Icon(AppIcons.ChevronUp, "Move ${destination.label} up", tint = if (index > 0) Ink.Text else Ink.Handle)
                        }
                        IconButton(onClick = { onChange(configuration.move(destination, 1)) }, enabled = index < configuration.order.lastIndex) {
                            Icon(AppIcons.ChevronDown, "Move ${destination.label} down", tint = if (index < configuration.order.lastIndex) Ink.Text else Ink.Handle)
                        }
                        Switch(checked = shown, onCheckedChange = { onChange(configuration.showing(destination, it)) },
                            enabled = !movedUp && (!shown || configuration.canHide(destination)),
                            modifier = Modifier.semantics { contentDescription = "Show ${destination.label}" },
                            colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent))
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
