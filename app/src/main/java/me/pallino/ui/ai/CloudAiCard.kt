package me.pallino.ui.ai

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.SavedAiKey
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/** The service AI in the cloud runs on, each by its logo, and the user's key for the one picked ([onKey] to change it). */
@Composable
fun CloudAiCard(picked: CloudAi, keys: Map<CloudAi, SavedAiKey>, onPick: (CloudAi) -> Unit, onKey: (CloudAi) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.Chip).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text("Cloud service", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("Only the one picked is used. Each has its own key.", color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CloudAi.entries.forEach { service ->
                val on = service == picked
                // on the surface, not filled with the accent: a logo keeps its own colours
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Ink.Surface)
                        .border(2.dp, if (on) Ink.Accent else Color.Transparent, RoundedCornerShape(14.dp))
                        .selectable(selected = on, role = Role.RadioButton) { onPick(service) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    Image(painterResource(service.ui.logo), null, Modifier.size(22.dp))
                    Text(service.ui.name, color = Ink.Text, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { onKey(picked) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(picked.ui.keyName, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    keys[picked]?.let { "Saved, ends in ${it.ending}" } ?: "Not set: AI in the cloud needs your own",
                    color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
            Icon(AppIcons.ChevronRight, null, tint = Ink.Faint, modifier = Modifier.size(18.dp))
        }
    }
}
