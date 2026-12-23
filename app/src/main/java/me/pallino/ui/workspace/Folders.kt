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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk

/** The paper a note's sheet is drawn on. */
private val Paper = Color(0xFFFFFDFA)

/**
 * What stands for a folder: its [icon] in its [color], the shape of a space or the icon of a project, and nothing drawn
 * around it. A project with no icon of its own has a label.
 */
@Composable
fun FolderGlyph(color: Color, icon: ImageVector?, modifier: Modifier = Modifier, size: Dp = 34.dp) =
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(icon ?: AppIcons.Tag, null, tint = color, modifier = Modifier.size(size * 0.8f))
    }

/** A note among folders: a sheet of paper with its corner folded, its edge and its lines in [color], as tall as a folder. */
@Composable
fun NoteGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    Canvas(modifier.size(width = size * 1.18f, height = size)) {
        val h = this.size.height
        val w = h * 0.8f
        val left = (this.size.width - w) / 2
        val fold = h * 0.26f
        val line = h * 0.06f
        val sheet = Path().apply {
            moveTo(left, 0f)
            lineTo(left + w - fold, 0f)
            lineTo(left + w, fold)
            lineTo(left + w, h)
            lineTo(left, h)
            close()
        }
        val soft = Stroke(line, join = StrokeJoin.Round)
        drawPath(sheet, lerp(color, Paper, 0.88f))
        drawPath(sheet, color, style = soft)
        // the corner turned over
        drawPath(
            Path().apply {
                moveTo(left + w - fold, 0f)
                lineTo(left + w - fold, fold)
                lineTo(left + w, fold)
                close()
            },
            color,
        )
        listOf(0.46f to 0.72f, 0.62f to 0.72f, 0.78f to 0.5f).forEach { (y, end) ->
            drawLine(lerp(color, Paper, 0.35f), Offset(left + w * 0.22f, h * y), Offset(left + w * end, h * y), line, StrokeCap.Round)
        }
    }
}

/** A folder as a page shows it: its [name], what it holds ([count], in words [detail]), and its look ([color], [icon]). */
@Immutable
data class FolderItem(
    val key: String,
    val name: String,
    val detail: String,
    val color: Color,
    val icon: ImageVector?,
    val target: PathTarget,
    val count: Int = 0,
)

/** A folder to open: on a card with a little of its colour, its glyph, name and what it holds. */
@Composable
fun FolderCard(item: FolderItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .clip(shape)
            .background(lerp(WorkspaceInk.Page, item.color, 0.06f))
            .border(1.dp, lerp(WorkspaceInk.Line, item.color, 0.18f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Folder ${item.name}, ${item.detail}" }
            .heightIn(min = 60.dp)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderGlyph(item.color, item.icon)
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Ink.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail, color = Ink.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.ChevronRight, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
    }
}

/**
 * Folders in one low row, scrolled sideways when they don't fit, for a page that is about what is in them: a small mark in
 * each one's colour, its name and [count] of what it holds.
 */
@Composable
fun FolderPills(items: List<FolderItem>, onOpen: (PathTarget) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.key }) { f ->
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier
                    .clip(shape)
                    .background(lerp(WorkspaceInk.Page, f.color, 0.1f))
                    .clickable(role = Role.Button, onClick = { onOpen(f.target) })
                    .semantics(mergeDescendants = true) { contentDescription = "Folder ${f.name}, ${f.detail}" }
                    .height(40.dp)
                    .padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FolderGlyph(f.color, f.icon, size = 19.dp)
                Text(f.name, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${f.count}", color = Ink.Muted, fontSize = 13.sp)
            }
        }
    }
}
