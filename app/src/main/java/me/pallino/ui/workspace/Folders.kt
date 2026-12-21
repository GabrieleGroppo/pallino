package me.pallino.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk

/** The paper inside a folder, and the ink of the mark on its front. */
private val Paper = Color(0xFFFFFDFA)
private val MarkInk = Color(0xFF241D17)

/**
 * A folder drawn as on the web: its back with the tab in [color], a sheet of paper, the front a soft gradient of it with
 * [icon] on it. [pale] for a space's folders, lighter, so the spaces' own colours stay the brighter ones.
 */
@Composable
fun FolderGlyph(color: Color, icon: ImageVector?, modifier: Modifier = Modifier, size: Dp = 34.dp, pale: Boolean = false) {
    Box(modifier.size(width = size * 1.18f, height = size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = size * 1.18f, height = size)) {
            val w = this.size.width
            val h = this.size.height
            val r = CornerRadius(h * 0.1f)
            // the back, with its tab at the top left
            drawRoundRect(color, Offset(0f, 0f), Size(w * 0.44f, h * 0.3f), r)
            drawRoundRect(color, Offset(0f, h * 0.12f), Size(w, h * 0.88f), r)
            // a sheet of paper peeping out
            drawRoundRect(Paper, Offset(w * 0.07f, h * 0.2f), Size(w * 0.86f, h * 0.5f), CornerRadius(h * 0.05f))
            // the front
            val top = lerp(color, Color.White, if (pale) 0.78f else 0.52f)
            val bottom = lerp(color, Color.White, if (pale) 0.55f else 0.24f)
            drawRoundRect(Brush.verticalGradient(listOf(top, bottom), startY = h * 0.3f, endY = h), Offset(0f, h * 0.3f), Size(w, h * 0.7f), r)
        }
        if (icon != null) Icon(
            icon, null, tint = lerp(color, MarkInk, 0.32f),
            modifier = Modifier.padding(top = size * 0.3f).size(size * 0.4f),
        )
    }
}

/** A folder as a page shows it: its [name], what it holds ([detail]), and its look ([color], [icon], [pale]). */
@Immutable
data class FolderItem(
    val key: String,
    val name: String,
    val detail: String,
    val color: Color,
    val icon: ImageVector?,
    val target: PathTarget,
    val pale: Boolean = false,
    /** The folder the page is showing now. */
    val selected: Boolean = false,
)

/** A folder to open: on a card in the path bar's colour, its glyph, name and what it holds; [FolderItem.selected] outlined. */
@Composable
fun FolderCard(item: FolderItem, onClick: () -> Unit, modifier: Modifier = Modifier, chevron: Boolean = true) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .clip(shape)
            .background(WorkspaceInk.Toolbar)
            .border(if (item.selected) 1.5.dp else 1.dp, if (item.selected) Ink.Outline else WorkspaceInk.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = item.selected
                contentDescription = "Folder ${item.name}, ${item.detail}"
            }
            .heightIn(min = 60.dp)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderGlyph(item.color, item.icon, pale = item.pale)
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Ink.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail, color = Ink.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (chevron) Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
    }
}

/** Folders side by side, scrolled sideways when they don't fit: the spaces of an overview, or a space's projects. */
@Composable
fun FolderStrip(items: List<FolderItem>, onOpen: (PathTarget) -> Unit, modifier: Modifier = Modifier, start: Dp = 16.dp) {
    if (items.isEmpty()) return
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = start),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.key }) { item ->
            FolderCard(item, { onOpen(item.target) }, Modifier.width(184.dp), chevron = false)
        }
    }
}
