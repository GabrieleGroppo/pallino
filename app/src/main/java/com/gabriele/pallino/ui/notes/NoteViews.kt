package com.gabriele.pallino.ui.notes

import androidx.compose.ui.graphics.vector.ImageVector
import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected as isSelected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.notes.isDiagram
import com.gabriele.pallino.logic.notes.References
import com.gabriele.pallino.ui.notes.CardFormula
import com.gabriele.pallino.ui.notes.NoteCardUi
import com.gabriele.pallino.ui.notes.NoteLine
import com.gabriele.pallino.ui.notes.ProvideFormulaMeasurer
import com.gabriele.pallino.ui.notes.calloutLook
import com.gabriele.pallino.ui.notes.calloutTitle
import com.gabriele.pallino.ui.notes.markdownText
import com.gabriele.pallino.ui.notes.quoteLines
import com.gabriele.pallino.ui.bookmarks.BookmarkWebPreview
import com.gabriele.pallino.ui.notes.CardPicture
import com.gabriele.pallino.ui.AppIcons

/** Marker colour for ==highlight==; text on it is always dark ([HighlightInk]) so it reads on any background. */
val HighlightBg = Color(0xFFFFE27A)
val HighlightInk = Color(0xFF1B1B21)

/** Behind #tags: a translucent shade, so they read on a space colour and on a card alike (lighter on dark cards). */
val TagBg get() = if (Appearance.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)

/** The line under a note's title, that sets it apart from the Markdown below. */
@Composable
fun TitleRule(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * Compact card used in the Notes grid and in Search results, drawn from what [n] has ready: the start of its text, with
 * no title over it (a first heading leads, a little bigger) unless it is a list, tag-only lines as chips at the bottom. [selected] is null unless notes are
 * being selected. At the bottom, where it is ([NotePlace]): [showSpace] and its [project] (null when the page is in it).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteCard(
    n: NoteCardUi, space: Space, selected: Boolean? = null, onLongClick: (() -> Unit)? = null,
    showSpace: Boolean = true, project: String? = null, projectIcon: ImageVector = AppIcons.Folder,
    date: String? = null, onClick: () -> Unit,
) {
    val c = space
    val bookmark = n.bookmark
    val blocks = n.blocks
    val refs = remember(n.links) { if (n.links.isEmpty()) References.None else References(n.links) }
    val tags = n.tags
    val progress = n.progress
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(c.cardBrush)
            .border(if (selected == true) 2.dp else 1.dp, if (selected == true) c.onCard else c.cardEdge, RoundedCornerShape(20.dp))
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
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        // the typeface of notes for its text; the space's name below keeps the app's. A note's name, never over its
        // text, is what TalkBack calls it; a list has its title over its items
        val titled = n.type == NoteType.List
        Column(if (titled) Modifier else Modifier.semantics { contentDescription = n.title }) {
            ProvideTextStyle(TextStyle(fontFamily = NoteFamily)) {
                if (titled) {
                    Text(n.title, color = c.onCard, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, modifier = Modifier.padding(end = 18.dp))
                    TitleRule(c.onCard.copy(alpha = 0.18f), Modifier.padding(vertical = 6.dp))
                }
                if (bookmark != null) {
                    BookmarkWebPreview(bookmark, c.onCard, compact = true)
                } else if (blocks.isEmpty()) {
                    // nothing written yet: its name, faint, so the card isn't blank (a list's is its title, above)
                    if (!titled) Text(n.title, color = c.onCard.copy(alpha = 0.6f), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(end = 18.dp))
                } else Column(Modifier.padding(end = 18.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val tasks = LocalNoteTasks.current
                    blocks.forEach { written ->
                        // a task: its box and title as the task has them now
                        val b = written.task?.let { id -> tasks?.tasks?.get(id)?.let { t -> written.copy(text = t.title, done = t.done) } } ?: written
                        // code as it is written, its first lines
                        if (b.kind == BlockKind.Rule) {
                            TitleRule(c.onCard.copy(alpha = 0.18f), Modifier.padding(vertical = 3.dp))
                        } else if (b.kind == BlockKind.Table) {
                            // a table's first rows, their cells separated by " · "
                            NoteLine(markdownText(b.text, refs = refs), c.onCard, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        } else if (b.isDiagram) {
                            CardDiagram(b.text, cardDiagramLook(c.cardBg, c.onCard, c.main)) { CardCode(b.text, c.onCard) }
                        } else if (b.kind == BlockKind.Code) {
                            CardCode(b.text, c.onCard)
                        } else if (b.kind == BlockKind.Math) {
                            CardFormula(b.text, c.onCard, 13.sp) { CardCode(b.text, c.onCard) }
                        } else if (b.kind == BlockKind.Image) {
                            CardPicture(b.marker, b.text, c.onCard)
                        } else Row(
                            Modifier.padding(start = 14.dp * b.level).then(if (b.kind == BlockKind.Quote) Modifier.height(IntrinsicSize.Min) else Modifier),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when (b.kind) {
                                BlockKind.Todo, BlockKind.Task -> {
                                    // a task's box is round, as tasks are
                                    val shape = if (b.kind == BlockKind.Task) RoundedCornerShape(50) else RoundedCornerShape(3.dp)
                                    Box(
                                        Modifier
                                            .padding(top = 3.dp)
                                            .size(12.dp)
                                            .background(if (b.done) c.onCard else Color.Transparent, shape)
                                            .border(1.5.dp, c.onCard, shape),
                                    )
                                }
                                BlockKind.Bullet -> Text("•", color = c.onCard, fontSize = 13.sp)
                                BlockKind.Numbered -> Text(b.marker, color = c.onCard, fontSize = 13.sp)
                                // a quote's bar; a callout's in its kind's colour
                                BlockKind.Quote -> Box(
                                    Modifier
                                        .width(2.dp)
                                        .fillMaxHeight()
                                        .background(b.callout?.let { calloutLook(it.kind).first.accent } ?: c.onCard.copy(alpha = 0.45f)),
                                )
                                else -> {}
                            }
                            NoteLine(
                                markdownText(
                                    when {
                                        b.kind != BlockKind.Quote -> b.text
                                        b.callout != null -> "**${calloutTitle(b.callout)}:** ${quoteLines(b.text)}"
                                        else -> quoteLines(b.text)
                                    },
                                    refs = refs,
                                ),
                                // a first-level heading as big as a list's title: it is what leads a note
                                c.onCard, fontSize = if (b.kind == BlockKind.H1) 15.sp else 13.sp, lineHeight = if (b.kind == BlockKind.H1) 20.sp else 18.sp,
                                fontWeight = if (b.kind == BlockKind.H1 || b.kind == BlockKind.H2 || b.kind == BlockKind.H3) FontWeight.Bold else null,
                                textDecoration = if (b.done) TextDecoration.LineThrough else null,
                                maxLines = 3, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (tags.isNotEmpty() || date != null) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.forEach { t ->
                        Text(
                            "#$t", color = c.onCard, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Ink.Surface.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (date != null) NoteDate(date, c, Modifier.align(Alignment.CenterVertically))
                }
            }
            if (showSpace || project != null || progress != null) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NotePlace(c, showSpace, project, Modifier.weight(1f), projectIcon)
                    progress?.let { (done, all) ->
                        Text("$done/$all", color = c.onCard.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        if (selected == true) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(22.dp).background(c.onCard, CircleShape), Alignment.Center) {
                Icon(AppIcons.Check, null, tint = c.cardBg, modifier = Modifier.size(14.dp))
            }
        } else if (n.isTemplate) {
            Icon(AppIcons.Template, "Template", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        } else if (n.archived) {
            Icon(AppIcons.ArchiveSmall, "Archived", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        } else if (n.pinned) {
            Icon(AppIcons.PinSmall, "Pinned", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        }
    }
}

@Composable
internal fun NoteDate(date: String, space: Space, modifier: Modifier = Modifier) {
    Text(date, color = space.onCard.copy(alpha = 0.65f), fontSize = 12.sp, lineHeight = 16.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * Where a note is, at the bottom of its card or row: its space's dot and name, with its [project] after it; or, where
 * the page is in that space already ([showSpace] false), the project alone with its folder, and nothing without one.
 * [modifier] is the text's.
 */
@Composable
internal fun RowScope.NotePlace(c: Space, showSpace: Boolean, project: String?, modifier: Modifier = Modifier, projectIcon: ImageVector = AppIcons.Folder) {
    if (showSpace) {
        Box(Modifier.size(8.dp).background(c.main, CircleShape))
        Text(
            if (project != null) "${c.name} · $project" else c.name, color = c.ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier,
        )
    } else if (project != null) {
        Icon(projectIcon, null, tint = c.ink, modifier = Modifier.size(13.dp))
        Text(project, color = c.ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
    } else {
        Spacer(modifier)
    }
}

/** Code on a card: its first three lines; without wrapping, Ellipsis would cut after the first line, so they are cut at the side. */
@Composable
private fun CardCode(code: String, color: Color) {
    val lines = code.lines()
    Text(
        lines.take(3).joinToString("\n") + if (lines.size > 3) " …" else "",
        color = color, fontSize = 12.sp, lineHeight = 16.sp, fontFamily = CodeFamily,
        style = LocalTextStyle.current.copy(fontFeatureSettings = CODE_AS_WRITTEN),
        overflow = TextOverflow.Clip, softWrap = false,
        modifier = Modifier.fillMaxWidth().background(TagBg, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/**
 * Two-column masonry of note cards, each on its space ([spaces], by id). With [onLongPress] they can be selected;
 * [selected] has those that are.
 */
@Composable
fun NoteGrid(
    notes: List<NoteCardUi>, onOpen: (NoteId) -> Unit, spaces: Map<SpaceId, Space>, selected: Set<NoteId> = emptySet(),
    onLongPress: ((NoteId) -> Unit)? = null,
) {
    ProvideFormulaMeasurer { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(0, 1).forEach { col ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                notes.filterIndexed { i, _ -> i % 2 == col }.forEach { n ->
                    spaces[n.space]?.let { space ->
                        NoteCard(
                            n, space, selected = if (selected.isEmpty()) null else n.id in selected,
                            onLongClick = onLongPress?.let { press -> { press(n.id) } },
                        ) { onOpen(n.id) }
                    }
                }
            }
        }
    } }
}
