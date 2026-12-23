package me.pallino.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.BlockKind
import me.pallino.logic.notes.References
import me.pallino.logic.notes.noteReferences
import me.pallino.logic.notes.inlineSegments
import me.pallino.logic.notes.parseBlocks
import me.pallino.ui.AppIcons
import me.pallino.ui.fadeScrollEdges
import me.pallino.ui.theme.CODE_AS_WRITTEN
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Header
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.pallino.ui.common.LocalMessages
import me.pallino.data.attachments.Picture

/**
 * Inline Markdown (**bold**, *italic*, `code`, #tag, links) as styled text. A link is underlined; with [onLink] a tap on
 * it opens it (on a card, which is a button already, it is only underlined).
 */
fun markdownText(s: String, onLink: ((String) -> Unit)? = null, refs: References = References.None): AnnotatedString = buildAnnotatedString {
    inlineSegments(s, refs).forEach { seg ->
        val style = SpanStyle(
            fontWeight = if (seg.bold || seg.tag) FontWeight.Bold else null,
            fontStyle = if (seg.italic) FontStyle.Italic else null,
            textDecoration = if (seg.link != null) TextDecoration.Underline else null,
            fontFamily = if (seg.code) CodeFamily else null,
            fontFeatureSettings = if (seg.code) CODE_AS_WRITTEN else null,
            background = if (seg.tag || seg.code) TagBg else Color.Unspecified,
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
    val messages = LocalMessages.current
    return remember(uriHandler, messages) {
        { url -> runCatching { uriHandler.openUri(url) }.onFailure { messages?.show("No app can open this link") } }
    }
}

/** Past this a note's text is read off the main thread: a long note opens at once, its blocks a moment after. */
internal const val READ_APART_CHARS = 8 * 1024

/**
 * A block as the preview compares it, by what it holds: read again after a tick, the blocks that didn't change are
 * equal to the ones before and aren't drawn again.
 */
@Immutable
private data class Shown(val block: Block)

/** A note's text read for the preview: its blocks and what its "[id]: https://…" lines define. */
@Immutable
private data class Read(val blocks: List<Shown>, val refs: References)

private fun read(body: String) = Read(parseBlocks(body).map(::Shown), noteReferences(body))

/**
 * [body] read: at once for a short note, as the tests and the cards want it; off the main thread for a long one, null
 * until the first reading, then the reading before until the new one is done.
 */
@Composable
private fun rememberRead(body: String): Read? =
    if (body.length <= READ_APART_CHARS) remember(body) { read(body) }
    else produceState<Read?>(null, body) { value = withContext(Dispatchers.Default) { read(body) } }.value

/**
 * A note rendered on a header ([h]: the grey of a header), with tappable to-dos and links; the line
 * [titleLine], the heading the title above it is taken from, isn't shown again. [scrollable], it is a lazy list: only
 * the blocks in sight are made.
 */
@Composable
fun NotePreview(
    body: String, h: Header, modifier: Modifier = Modifier, titleLine: Int? = null, scrollable: Boolean = true,
    /** The sizes of the pictures it shows, by file name: their room is kept before they are read. */
    pictures: Map<String, Picture> = emptyMap(),
    /** What comes before the text and scrolls with it (the note's title). */
    header: (@Composable () -> Unit)? = null,
    /**
     * The line of the text to start from, a third of the way down, as soon as it is read: where the cursor was. Once
     * only, and not when the page was scrolled meanwhile.
     */
    startLine: Int? = null,
    onToggle: (Int) -> Unit,
) {
    val read = rememberRead(body)
    val openLink = rememberLinkOpener()
    val refs = read?.refs ?: References.None
    val md = remember(openLink, refs) { { s: String -> markdownText(s, openLink, refs) } }
    val blocks = remember(read, titleLine) { read?.blocks.orEmpty().filterNot { it.block.line == titleLine } }
    val nothing = read != null && read.blocks.isEmpty()
    // the room above each block, as the text has it: lines of a paragraph close, a list's items a little apart, more
    // where an empty line is written (another paragraph, another part); the first block none
    val gaps = remember(blocks, body) {
        val lines = body.split('\n')
        blocks.mapIndexed { i, s ->
            val b = s.block
            val before = blocks.getOrNull(i - 1)?.block
            when {
                before == null -> if (header != null) BLOCK_GAP else 0.dp
                b.line > 0 && lines.getOrNull(b.line - 1)?.isBlank() == true -> PARAGRAPH_GAP
                b.kind in LIST_BLOCKS && before.kind in LIST_BLOCKS -> ITEM_GAP
                else -> BLOCK_GAP
            }
        }
    }
    // the typeface of notes for all that is written in it
    ProvideTextStyle(NoteText.body) {
        val list = rememberLazyListState()
        var started by remember { mutableStateOf(false) }
        LaunchedEffect(startLine, blocks) {
            if (!scrollable || started || startLine == null || blocks.isEmpty()) return@LaunchedEffect
            started = true
            if (list.firstVisibleItemIndex != 0 || list.firstVisibleItemScrollOffset != 0) return@LaunchedEffect
            val block = blocks.indexOfLast { it.block.line <= startLine }.coerceAtLeast(0)
            val index = (if (header != null) 1 else 0) + block
            list.scrollToItem(index)
            // the block a third of the way down, with what comes before it above; near the end of the note the
            // list can't go so far, and the block stays where the end of the text leaves it
            val shown = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return@LaunchedEffect
            list.scrollBy(shown.offset - list.layoutInfo.viewportSize.height / 3f)
        }
        if (scrollable) LazyColumn(modifier.fillMaxWidth(), state = list) {
            if (header != null) item(key = "header", contentType = "header") { header() }
            if (nothing) item(key = "nothing") { Text("Nothing to preview yet.", color = h.fg) }
            itemsIndexed(blocks, key = { _, it -> it.block.line }, contentType = { _, it -> it.block.kind }) { i, it ->
                Box(Modifier.padding(top = gaps.getOrElse(i) { BLOCK_GAP })) { PreviewBlock(it, h, md, pictures, onToggle) }
            }
        } else Column(modifier.fillMaxWidth()) {
            header?.invoke()
            if (nothing) Text("Nothing to preview yet.", color = h.fg)
            blocks.forEachIndexed { i, it ->
                key(it.block.line) { Box(Modifier.padding(top = gaps.getOrElse(i) { BLOCK_GAP })) { PreviewBlock(it, h, md, pictures, onToggle) } }
            }
        }
    }
}

/** One block of a note, drawn as its kind is. */
@Composable
private fun PreviewBlock(shown: Shown, h: Header, md: (String) -> AnnotatedString, pictures: Map<String, Picture>, onToggle: (Int) -> Unit) {
    val b = shown.block
    when (b.kind) {
        BlockKind.Image -> NotePicture(b.marker, b.text, pictures[pictureName(b.marker)], h.fg, b.width)
        BlockKind.Code -> {
            val copy = rememberCopier()
            CodeBlock(b.text, h, onCopy = { copy(b.text) })
        }
        BlockKind.Rule -> TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(vertical = 8.dp))
        BlockKind.Quote -> QuoteBlock(b, h, md)
        // a task: drawn as the task it is, its box ticking it and the rest opening it
        BlockKind.Task -> {
            val tasks = LocalNoteTasks.current
            val id = b.task.orEmpty()
            NoteTaskBlock(tasks?.tasks?.get(id), b.text, h, space = tasks?.spaceOf(id), onToggle = tasks?.let { { it.toggle(id) } }, onOpen = tasks?.let { { it.open(id) } })
        }
        else -> TextBlock(b, h, md, onToggle)
    }
}

/** A heading, a paragraph, a quote or a list item, with its tick, dot or number. */
@Composable
private fun TextBlock(b: Block, h: Header, md: (String) -> AnnotatedString, onToggle: (Int) -> Unit) {
    val heading = when (b.kind) {
        BlockKind.H1 -> 1
        BlockKind.H2 -> 2
        BlockKind.H3 -> 3 + b.level
        else -> 0
    }
    Row(
        // a sub-item sits one step in for each level; a heading has room above it
        Modifier.padding(
            top = if (heading > 0) NoteText.spaceAbove(heading) else 0.dp,
            start = if (heading > 0) 0.dp else 28.dp * b.level,
        ),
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
            BlockKind.Numbered -> Text(b.marker, color = h.fg, fontWeight = FontWeight.Medium)
            else -> {}
        }
        val style = when (heading) {
            0 -> NoteText.reading
            1 -> NoteText.h1
            2 -> NoteText.h2
            3 -> NoteText.h3
            else -> NoteText.h4
        }
        Text(
            remember(b.text, md) { md(b.text) },
            // a small heading in a lighter colour, a ticked item or a quote a little lighter too
            color = h.fg.copy(alpha = if (b.done || heading > 3) 0.8f else 1f),
            modifier = Modifier.weight(1f).padding(top = if (b.kind == BlockKind.Todo) 2.dp else 0.dp),
            style = style,
            textDecoration = if (b.done) TextDecoration.LineThrough else null,
        )
    }
}

/**
 * A quote: a bar on its left and its text a little lighter than the page's; a quote in a quote (">>") is a step in,
 * with a bar of its own.
 */
@Composable
private fun QuoteBlock(b: Block, h: Header, md: (String) -> AnnotatedString) {
    Row(
        Modifier.padding(start = 16.dp * b.level).fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(h.fg.copy(alpha = 0.45f)))
        Text(remember(b.text, md) { md(quoteLines(b.text)) }, color = h.fg.copy(alpha = 0.85f), modifier = Modifier.padding(vertical = 2.dp))
    }
}

/** A quote's lines as they read: an item in it ("- milk") has its dot. */
internal fun quoteLines(text: String): String = text.lines().joinToString("\n") { it.replace(quoteItemRe, "$1• ") }

private val quoteItemRe = Regex("^(\\s*)[-*+] (?!\\[)")

/** A code block as it is written, in a typewriter font: long lines scroll sideways instead of wrapping. [onCopy] is the button in its corner. */
@Composable
private fun CodeBlock(code: String, h: Header, onCopy: () -> Unit) {
    val scroll = rememberScrollState()
    Box {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(h.fill)
                .fadeScrollEdges(scroll)
                .horizontalScroll(scroll)
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 44.dp),
        ) {
            Text(
                code, color = h.fg, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = CodeFamily, softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = CODE_AS_WRITTEN),
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "Copy the code", onClick = onCopy)
                .semantics { contentDescription = "Copy code" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Copy, null, tint = h.fg.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        }
    }
}

/** Copies a text to the phone's clipboard, saying so. */
@Composable
private fun rememberCopier(): (String) -> Unit {
    val context = LocalContext.current
    val messages = LocalMessages.current
    return remember(context, messages) {
        { text ->
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Code", text))
            messages?.show("Copied")
        }
    }
}

/** Between two blocks of a note read: two lines of a paragraph, a quote after a line… */
private val BLOCK_GAP: Dp = 6.dp

/** Between two items of a list, a little more, so each reads apart. */
private val ITEM_GAP: Dp = 8.dp

/** Where the text has an empty line: another paragraph, another part. */
private val PARAGRAPH_GAP: Dp = 12.dp

private val LIST_BLOCKS = setOf(BlockKind.Todo, BlockKind.Bullet, BlockKind.Numbered)
