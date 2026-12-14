package com.gabriele.pallino.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.projects.ProjectIconKeys
import com.gabriele.pallino.ui.theme.Ink

/**
 * The icons a project can have, the folder ("No icon") first: [selected] (a key, empty for none) on a disc of
 * [accent], the one [suggested] by the name ringed in it while none is chosen.
 */
@Composable
fun ProjectIconGrid(selected: String, accent: Color, onSelect: (String) -> Unit, modifier: Modifier = Modifier, suggested: String? = null) {
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        (listOf("") + ProjectIconKeys.all).forEach { key ->
            val on = key == selected
            val ringed = !on && selected.isEmpty() && key == suggested
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (on) accent else Color.Transparent)
                    .then(if (ringed) Modifier.border(2.dp, accent, CircleShape) else Modifier)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(key) }
                    .semantics { contentDescription = label(key) + if (ringed) " (suggested)" else "" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(ProjectIcons.of(key), null, tint = if (on) Color.White else Ink.Muted, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** What an icon is called, for TalkBack: "No icon", "Book"… */
private fun label(key: String): String = if (key.isEmpty()) "No icon" else key.replaceFirstChar { it.uppercase() } + " icon"
