package me.pallino.ui.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.SpaceId
import me.pallino.ui.AppIcons
import me.pallino.ui.common.DragHandle
import me.pallino.ui.common.ReorderableColumn
import me.pallino.ui.pool.PageTitle
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.main
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** The green of the spaces, as on the user's page. */
internal val SpacesColour = Color(0xFF438776)

/** The room between two spaces of the list. */
private val Gap = 10.dp

/**
 * Every space with what it holds. A tap opens its page (its people, its colour and prompt); the handle at the right drags
 * it to another place ([onMove], the order they have everywhere), as do the Move up and Move down actions of a screen reader.
 */
@Composable
fun SpacesScreen(
    spaces: List<SpaceSummary>,
    onBack: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onOpenSettings: (SpaceId) -> Unit,
    onNewSpace: () -> Unit,
) {
    val byId = spaces.associateBy { it.space.id }

    Column(Modifier.fillMaxSize().background(Ink.Surface)) {
        PageTitle("Spaces", onBack, Modifier.statusBarsPadding())
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 16.dp, bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
                ReorderableColumn(spaces.map { it.space.id }, onMove, gap = Gap) { id, modifier, handle ->
                    byId[id]?.let { s ->
                        SpaceRow(s, modifier, onOpen = { onOpenSettings(id) }, handle)
                    }
                }
                NewSpaceRow(onNewSpace)
            }
        }
    }
}

/** After the spaces, the one that isn't there yet. */
@Composable
private fun NewSpaceRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Ink.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(SpacesColour, AppIcons.Plus)
        Text("New space", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A space of the list: its shape, name and what it holds, and the handle to drag it by. */
@Composable
private fun SpaceRow(s: SpaceSummary, modifier: Modifier, onOpen: () -> Unit, handle: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(lerp(Ink.Surface, s.space.main, 0.06f))
            .border(1.dp, lerp(Ink.Line, s.space.main, 0.18f), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Open ${s.space.name}", onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glyph(s.space.main, SpaceShapes.of(s.space.palette).fill)
            Column(Modifier.weight(1f)) {
                Text(s.space.name, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${s.openTasks} open ${if (s.openTasks == 1) "task" else "tasks"}" + if (s.projects > 0) " · ${s.projects} proj." else "",
                    color = Ink.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DragHandle(s.space.name, handle)
    }
}

/** What is at the start of a row: the shape of a space, or the plus of the one that isn't there yet. */
@Composable
private fun Glyph(color: Color, icon: ImageVector) = Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = color, modifier = Modifier.size(27.dp))
}
