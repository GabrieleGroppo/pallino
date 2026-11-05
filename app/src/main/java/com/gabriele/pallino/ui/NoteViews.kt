package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.logic.listStyle
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.notes.inlineSegments
import com.gabriele.pallino.logic.isTagLine
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.notes.parseBlocks
import com.gabriele.pallino.logic.notes.titleHeadingLine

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
 * Inline Markdown (**bold**, *italic*, _underline_, ~~strike~~, ==highlight==, `code`, #tag, links) as styled text. A link is underlined;
 * with [onLink] a tap on it opens it (on a card, which is a button already, it is only underlined).
 */
fun markdownText(s: String, onLink: ((String) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
    inlineSegments(s).forEach { seg ->
        val style = SpanStyle(
            fontWeight = if (seg.bold || seg.tag) FontWeight.Bold else null,
            fontStyle = if (seg.italic) FontStyle.Italic else null,
            textDecoration = TextDecoration.combine(
                listOfNotNull(
                    TextDecoration.Underline.takeIf { seg.underline || seg.link != null },
                    TextDecoration.LineThrough.takeIf { seg.strike },
                ),
            ),
            fontFamily = if (seg.code) FontFamily.Monospace else null,
            background = when {
                seg.highlight -> HighlightBg
                seg.tag || seg.code -> TagBg
                else -> Color.Unspecified
            },
            color = if (seg.highlight) HighlightInk else Color.Unspecified,
        )
        val link = seg.link
        if (link != null && onLink != null) {
            withLink(LinkAnnotation.Url(link, TextLinkStyles(style)) { onLink(link) }) { append(seg.text) }
        } else withStyle(style) { append(seg.text) }
    }
}

/** Opens a link of a note in the app that takes it, or says that none can. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    return remember(uriHandler, context) {
        { url ->
            runCatching { uriHandler.openUri(url) }.onFailure {
                Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/**
 * A note rendered on a header ([h]: a space colour, or grey in low colour), with tappable to-dos; the line
 * [titleLine], the heading the title above it is taken from, isn't shown again.
 */
@Composable
fun NotePreview(body: String, h: Header, modifier: Modifier = Modifier, titleLine: Int? = null, onToggle: (Int) -> Unit) {
    val all = remember(body) { parseBlocks(body) }
    val openLink = rememberLinkOpener()
    val blocks = remember(all, titleLine) { all.filterNot { it.line == titleLine } }
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (all.isEmpty()) Text("Nothing to preview yet.", color = h.fg, fontSize = 17.sp)
        blocks.forEach { b ->
            Row(
                // a sub-item sits one step in
                Modifier.padding(top = if (b.kind == BlockKind.H1 || b.kind == BlockKind.H2) 8.dp else 0.dp, start = if (b.level == 1) 28.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (b.kind) {
                    BlockKind.Todo -> Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Checkbox) { onToggle(b.line) }
                            .semantics { contentDescription = (if (b.done) "Mark as not done: " else "Mark as done: ") + b.text },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .background(if (b.done) h.fg else Color.Transparent, RoundedCornerShape(6.dp))
                                .border(2.dp, h.fg, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (b.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
                        }
                    }
                    BlockKind.Bullet -> ListDot(b.level, h.fg, Modifier.padding(top = 10.dp))
                    BlockKind.Numbered -> Text(b.marker, color = h.fg, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                    else -> {}
                }
                val (size, weight, lh) = when (b.kind) {
                    BlockKind.H1 -> Triple(24.sp, FontWeight.Bold, 30.sp)
                    BlockKind.H2 -> Triple(20.sp, FontWeight.Bold, 26.sp)
                    else -> Triple(17.sp, FontWeight.Normal, 25.sp)
                }
                Text(
                    markdownText(if (b.kind == BlockKind.Quote) "“${b.text}”" else b.text, openLink),
                    modifier = Modifier.weight(1f).padding(top = if (b.kind == BlockKind.Todo) 2.dp else 0.dp),
                    color = h.fg.copy(alpha = if (b.done) 0.8f else if (b.kind == BlockKind.Quote) 0.92f else 1f),
                    fontSize = size,
                    fontWeight = weight,
                    lineHeight = lh,
                    fontStyle = if (b.kind == BlockKind.Quote) FontStyle.Italic else null,
                    textDecoration = if (b.done) TextDecoration.LineThrough else null,
                )
            }
        }
    }
}

/** Compact card used in the Notes grid and in Search results. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteCard(n: Note, space: Space, onClick: () -> Unit) {
    val c = space
    // tag-only lines become chips at the bottom instead of text; the heading the title is taken from is the title
    val blocks = remember(n) { titleHeadingLine(n).let { title -> parseBlocks(n.body).filterNot { isTagLine(it.text) || it.line == title } }.take(6) }
    val tags = remember(n.tags, n.title, n.body) { (n.tags + noteTags(n.title + " " + n.body)).distinctBy { it.lowercase() } }
    // a list with ticks: how many are ticked, of how many
    val progress = remember(n.type, n.body) {
        if (n.type == NoteType.List && listStyle(n.body) == ListStyle.Checks) NoteStats(n.body).let { (it.todos - it.todosOpen) to it.todos } else null
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.cardBg)
            .clickable(onClickLabel = "Open note", onClick = onClick)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Column {
            Text(n.title, color = c.onCard, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, modifier = Modifier.padding(end = 18.dp))
            TitleRule(c.onCard.copy(alpha = 0.18f), Modifier.padding(vertical = 6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                blocks.forEach { b ->
                    Row(Modifier.padding(start = if (b.level == 1) 14.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (b.kind) {
                            BlockKind.Todo -> Box(
                                Modifier
                                    .padding(top = 3.dp)
                                    .size(12.dp)
                                    .background(if (b.done) c.onCard else Color.Transparent, RoundedCornerShape(3.dp))
                                    .border(1.5.dp, c.onCard, RoundedCornerShape(3.dp)),
                            )
                            BlockKind.Bullet -> Text("•", color = c.onCard, fontSize = 13.sp)
                            BlockKind.Numbered -> Text(b.marker, color = c.onCard, fontSize = 13.sp)
                            else -> {}
                        }
                        Text(
                            markdownText(b.text), color = c.onCard, fontSize = 13.sp, lineHeight = 18.sp,
                            fontWeight = if (b.kind == BlockKind.H1 || b.kind == BlockKind.H2) FontWeight.Bold else null,
                            fontStyle = if (b.kind == BlockKind.Quote) FontStyle.Italic else null,
                            textDecoration = if (b.done) TextDecoration.LineThrough else null,
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.forEach { t ->
                        Text(
                            "#$t", color = c.onCard, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Ink.Surface.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(c.main, CircleShape))
                Text(c.name, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                progress?.let { (done, all) ->
                    Text("$done/$all", color = c.onCard.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (n.isTemplate) {
            Icon(AppIcons.Template, "Template", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        } else if (n.archived) {
            Icon(AppIcons.ArchiveSmall, "Archived", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        } else if (n.pinned) {
            Icon(AppIcons.PinSmall, "Pinned", tint = c.onCard, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        }
    }
}

/** Two-column masonry of note cards. */
@Composable
fun NoteGrid(notes: List<Note>, onOpen: (Note) -> Unit, spaces: List<Space>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(0, 1).forEach { col ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                notes.filterIndexed { i, _ -> i % 2 == col }.forEach { n ->
                    spaces.firstOrNull { it.id == n.space }?.let { space -> NoteCard(n, space) { onOpen(n) } }
                }
            }
        }
    }
}
