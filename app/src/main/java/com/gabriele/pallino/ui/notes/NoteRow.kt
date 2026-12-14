package com.gabriele.pallino.ui.notes

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected as isSelected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.notes.References
import com.gabriele.pallino.logic.notes.isDiagram
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.NoteFamily
import com.gabriele.pallino.ui.theme.cardBg
import com.gabriele.pallino.ui.theme.cardBrush
import com.gabriele.pallino.ui.theme.cardEdge
import com.gabriele.pallino.ui.theme.onCard
import java.net.URI

/**
 * A note in list view shows up to three lines of text, starting in bold, then its place and tags.
 * [selected] is null unless notes are being selected.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteRow(
    n: NoteCardUi, space: Space, selected: Boolean? = null, onLongClick: (() -> Unit)? = null,
    showSpace: Boolean = true, project: String? = null, projectIcon: ImageVector = AppIcons.Folder,
    date: String? = null, onClick: () -> Unit,
) {
    val c = space
    val refs = remember(n.links) { if (n.links.isEmpty()) References.None else References(n.links) }
    val (lead, preview) = remember(n.blocks, n.bookmark) { rowLines(n) }
    // Keep room for the next block when there is one. Lists and bookmarks keep their single-line titles.
    val leadLimit = when {
        n.type == NoteType.List || n.type == NoteType.Bookmark -> 1
        preview.isNotBlank() -> 2
        else -> 3
    }
    val textHeight = with(LocalDensity.current) { 20.sp.toDp() * 3 + 3.dp }
    val footerHeight = with(LocalDensity.current) { 18.sp.toDp().coerceAtLeast(14.dp) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.cardBrush)
            .border(if (selected == true) 2.dp else 1.dp, if (selected == true) c.onCard else c.cardEdge, shape)
            .combinedClickable(
                onClickLabel = when (selected) {
                    null -> "Open note"
                    true -> "Deselect note"
                    false -> "Select note"
                },
                onLongClickLabel = "Select note".takeIf { selected == null && onLongClick != null },
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .then(if (selected != null) Modifier.semantics { isSelected = selected } else Modifier)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // no icon in front of a note: only while selecting, its round box, ticked when it is selected
        if (selected != null) Box(
            Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .then(if (selected) Modifier.background(c.onCard, CircleShape) else Modifier.border(2.dp, c.onCard.copy(alpha = 0.6f), CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(AppIcons.Check, null, tint = c.cardBg, modifier = Modifier.size(14.dp))
        }
        // a note's name, never shown over its text, is what TalkBack calls it; a list's title is in the row
        Column(
            Modifier.weight(1f).then(if (n.type == NoteType.List) Modifier else Modifier.semantics { contentDescription = n.title }),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Reserve three lines even for short notes, scaling with the reader's font size.
            Column(Modifier.height(textHeight), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // nothing written yet: its name, faint
                    Text(
                        if (lead.isBlank()) AnnotatedString(n.title) else markdownText(lead, refs = refs),
                        color = c.onCard.copy(alpha = if (lead.isBlank()) 0.6f else 1f), fontSize = 15.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold, fontFamily = NoteFamily,
                        maxLines = leadLimit, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    when {
                        n.isTemplate -> Unit // the Templates page says it
                        n.archived -> Icon(AppIcons.ArchiveSmall, "Archived", tint = c.onCard, modifier = Modifier.padding(top = 3.dp).size(14.dp))
                        n.pinned -> Icon(AppIcons.PinSmall, "Pinned", tint = c.onCard, modifier = Modifier.padding(top = 3.dp).size(14.dp))
                    }
                }
                if (preview.isNotBlank()) Text(
                    markdownText(preview, refs = refs), color = c.onCard.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp,
                    fontFamily = NoteFamily, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.fillMaxWidth().height(footerHeight),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (showSpace || project != null) NotePlace(c, showSpace, project, Modifier.weight(1f, fill = false), projectIcon)
                    if (n.tags.isNotEmpty()) Text(
                        n.tags.joinToString(" ") { "#$it" }, color = c.onCard.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                }
                n.progress?.let { (done, all) ->
                    Text("$done/$all", color = c.onCard.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                if (date != null) NoteDate(date, c)
            }
        }
    }
}

/**
 * [n]'s row as two parts, Markdown kept: the line in bold (its first block; a bookmark's page, a list's title) and what
 * follows it on one line ([rowPreview]). Both empty when nothing is written.
 */
internal fun rowLines(n: NoteCardUi): Pair<String, String> {
    n.bookmark?.let { b -> return b.title to rowPreview(n) }
    if (n.type == NoteType.List) return n.title to rowPreview(n)
    val parts = blockLines(n)
    return (parts.firstOrNull() ?: "") to parts.drop(1).joinToString("  ·  ")
}

/**
 * The start of [n]'s text on one line, Markdown kept: its first blocks one after the other, a to-do with its circle or
 * tick, a picture, a diagram or a formula said in a word; a bookmark's site and what it says of itself.
 */
internal fun rowPreview(n: NoteCardUi): String {
    n.bookmark?.let { b ->
        val site = runCatching { URI(b.url).host?.removePrefix("www.") }.getOrNull().orEmpty()
        return listOf(site, b.description).filter { it.isNotBlank() }.joinToString(" · ")
    }
    return blockLines(n).joinToString("  ·  ")
}

/** Each of [n]'s first blocks said on one line, as [rowPreview] has them. */
private fun blockLines(n: NoteCardUi): List<String> =
    n.blocks.mapNotNull { b ->
        when {
            b.kind == BlockKind.Rule -> null
            b.isDiagram -> "Diagram"
            b.kind == BlockKind.Image -> "Picture"
            b.kind == BlockKind.Math -> "Formula"
            b.kind == BlockKind.Code -> b.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let { "`$it`" }
            b.kind == BlockKind.Todo -> (if (b.done) "✓ " else "○ ") + b.text
            b.kind == BlockKind.Quote -> b.callout?.let { "**${calloutTitle(it)}:** " }.orEmpty() + quoteLines(b.text).replace('\n', ' ')
            else -> b.text.replace('\n', ' ')
        }?.takeIf { it.isNotBlank() }
    }
