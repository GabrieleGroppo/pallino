package me.pallino.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.attachments.Picture
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.LiveMarkdown.Embed
import me.pallino.logic.notes.LiveMarkdown.EmbedKind
import me.pallino.logic.notes.TablePlace
import me.pallino.logic.notes.WrittenTable
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Header
import kotlin.math.abs
import kotlin.math.ceil

/**
 * What a note's page gives its text for the parts drawn whole while it is written (diagrams, formulas, tables,
 * pictures, tasks): their look, on [h]; the note's [pictures], by their file's name; what the Copy of code does.
 */
internal class EmbedActions(val h: Header, val copy: (String) -> Unit, val pictures: Map<String, Picture> = emptyMap())

/**
 * How big the parts drawn whole are, as far as it is known: the formulas, measured a few at a time by [measureSome]
 * (the ones in sight first); the blocks, as they were drawn. What isn't known yet keeps its room by a guess, or for a
 * formula stays as it is written. [version] changes when what is known does, for the text to be drawn again.
 */
@Stable
internal class EmbedSizes(private val book: FormulaBook, private val density: Density, private val lineHeight: Float) {
    var version by mutableIntStateOf(0)
        private set

    /** The heights the blocks were drawn at, by what they hold. */
    private val drawn = HashMap<String, Int>()

    /** The table drawn last from each place of the text, its rows and its height: a letter typed in it changes little. */
    private val tables = HashMap<Int, Pair<Int, Int>>()

    private fun key(e: Embed) = e.kind.name + "\u0000" + e.info + "\u0000" + e.source

    /** The room above and below a block, apart from the text around it. */
    private val gap = with(density) { (GAP * 2).toPx() }

    /** [height] in lines of the text, with a little room around. */
    private fun lines(height: Float) = maxOf(1, ceil((height + gap) / lineHeight).toInt())

    /** The lines to keep for [e], as [LiveMarkdown.of] asks: 0 leaves it as it is written. */
    fun room(e: Embed): Int = when (e.kind) {
        EmbedKind.Formula -> if (book.measured(e.source, inLine = true) && book.size(e.source, true) != null) 1 else 0
        EmbedKind.Math -> if (!book.measured(e.source, inLine = false)) 0 else book.size(e.source, false)?.let { lines(it.height) } ?: 0
        else -> lines((drawn[key(e)] ?: guess(e)).toFloat())
    }

    /** How high a block is before it was drawn: its code's lines, a table's rows. */
    private fun guess(e: Embed): Int = with(density) {
        when (e.kind) {
            EmbedKind.Table -> {
                val rows = rows(e)
                tables[e.start]?.let { (before, height) -> maxOf(ROW.roundToPx(), height + (rows - before) * ROW.roundToPx()) } ?: (rows * ROW.roundToPx())
            }
            EmbedKind.Task -> 56.dp.roundToPx()
            EmbedKind.Picture -> 220.dp.roundToPx()
            else -> (e.source.count { it == '\n' } + 1).let { (it * 20).dp.roundToPx() + 20.dp.roundToPx() }
        }
    }

    /** A table's rows, its header too: its lines but the one of dashes. */
    private fun rows(e: Embed) = maxOf(1, e.source.count { it == '\n' })

    /** The width kept for the formula [e], in pixels, once measured. */
    fun formulaWidth(e: Embed): Float? = book.size(e.source, inLine = true)?.width

    /** [e] was drawn [height] pixels high: if that is not the room it has, the text is drawn again. */
    fun drawnAt(e: Embed, height: Int) {
        val k = key(e)
        val guessed = guess(e)
        if (e.kind == EmbedKind.Table) tables[e.start] = rows(e) to height
        val before = drawn[k]
        if (before != null && abs(before - height) <= 1) return
        drawn[k] = height
        if (lines((before ?: guessed).toFloat()) != lines(height.toFloat())) version++
    }

    /**
     * Measures the formulas of [live] not measured yet, those near [near] (a place of the written text) first, a few
     * at each frame so that the page keeps moving: the text is drawn again when the first lot is done, then now and
     * then, and at the end.
     */
    suspend fun measureSome(live: LiveMarkdown, near: Int) {
        val waiting = live.embeds.filter { (it.kind == EmbedKind.Formula || it.kind == EmbedKind.Math) && !book.measured(it.source, it.kind == EmbedKind.Formula) }
            .sortedBy { abs(it.start - near) }
        if (waiting.isEmpty()) return
        var i = 0
        var told = System.nanoTime()
        var first = true
        while (i < waiting.size) {
            withFrameNanos { }
            val until = System.nanoTime() + FRAME_BUDGET_NS
            while (i < waiting.size && System.nanoTime() < until) {
                val e = waiting[i++]
                book.size(e.source, e.kind == EmbedKind.Formula)
            }
            val now = System.nanoTime()
            // the ones in sight at once; the others in a few lots, each costing a new layout of the whole text
            if ((first && i >= minOf(waiting.size, IN_SIGHT)) || now - told > TELL_EVERY_NS || i == waiting.size) {
                first = false
                told = now
                version++
            }
        }
    }

    private companion object {
        const val FRAME_BUDGET_NS = 6_000_000L
        const val TELL_EVERY_NS = 700_000_000L
        /** A row of a table with words on one line. */
        val ROW = 37.dp
        /** About as many formulas as a screen shows. */
        const val IN_SIGHT = 60
    }
}

/** Where [e] is drawn in [layout]: a block across the text's width, a formula in its room in the line. */
internal fun embedRect(live: LiveMarkdown, layout: TextLayoutResult, e: Embed, sizes: EmbedSizes): Rect? {
    if (layout.layoutInput.text.text != live.shown) return null
    val r = live.shownRange(e)
    if (r.isEmpty() || r.last >= layout.layoutInput.text.length) return null
    val first = layout.getLineForOffset(r.first)
    if (e.block) {
        val last = layout.getLineForOffset(r.last)
        // across the room the text has, not only its longest line: a short note's too
        val width = layout.layoutInput.constraints.let { if (it.hasBoundedWidth) it.maxWidth else layout.size.width }
        return Rect(0f, layout.getLineTop(first), width.toFloat(), layout.getLineBottom(last))
    }
    val left = layout.getHorizontalPosition(r.first, true)
    val width = sizes.formulaWidth(e) ?: return null
    return Rect(left, layout.getLineTop(first), left + width, layout.getLineBottom(first))
}

/** Whether [e] takes its taps itself, over the text (LiveLayer): a table's cells, a picture. The text's field hands on the others'. */
private val Embed.touchable: Boolean get() = kind == EmbedKind.Table || kind == EmbedKind.Picture

/** The part drawn whole at [position] of [layout], but those that take their taps themselves. */
internal fun embedAt(live: LiveMarkdown, layout: TextLayoutResult, position: Offset, sizes: EmbedSizes, density: Density): Embed? {
    if (layout.layoutInput.text.text != live.shown) return null
    val line = layout.getLineForVerticalPosition(position.y)
    val at = live.toWritten(layout.getLineStart(line))
    val atEnd = live.toWritten(layout.getLineEnd(line))
    val slop = with(density) { 6.dp.toPx() }
    return live.embeds.firstOrNull { e ->
        e.drawn && !e.touchable && e.start <= atEnd && e.end >= at && embedRect(live, layout, e, sizes)?.inflate(slop)?.contains(position) == true
    }
}

/**
 * The diagrams, formulas and tasks of [live] drawn whole between [from] and [to] (pixels of [layout]), over the text: in
 * the room it keeps for them, the block at its top, a formula on the line's baseline. They take no taps: the text's
 * field hands them on ([embedAt]).
 */
@Composable
internal fun EmbedLayer(
    live: LiveMarkdown, layout: TextLayoutResult, from: Float, to: Float, sizes: EmbedSizes, book: FormulaBook, h: Header,
) {
    if (layout.layoutInput.text.text != live.shown) return
    val density = LocalDensity.current
    val gap = with(density) { GAP.toPx() }
    val tasks = LocalNoteTasks.current
    // each part known by what it is and how many alike come before it, not by where it is: writing above it moves it,
    // and it stays the same, drawn, rather than made again
    val seen = HashMap<Triple<EmbedKind, String, String>, Int>()
    live.embeds.forEach { e ->
        val same = Triple(e.kind, e.info, e.source)
        val nth = seen.getOrDefault(same, 0).also { seen[same] = it + 1 }
        if (!e.drawn || e.touchable) return@forEach
        val rect = embedRect(live, layout, e, sizes) ?: return@forEach
        if (rect.bottom < from || rect.top > to) return@forEach
        // where a formula goes: on the line's baseline, or in the middle of the room of one on lines of its own
        val formulaAt: IntOffset? = when (e.kind) {
            EmbedKind.Formula -> book.size(e.source, inLine = true)?.let { f ->
                val baseline = layout.getLineBaseline(layout.getLineForOffset(live.shownRange(e).first))
                IntOffset(rect.left.toInt(), (baseline - f.baseline).toInt())
            }
            EmbedKind.Math -> book.size(e.source, inLine = false)?.let { f ->
                IntOffset(((rect.width - f.width).coerceAtLeast(0f) / 2).toInt(), (rect.top + (rect.height - f.height) / 2).toInt())
            }
            else -> null
        }
        key(e.kind, e.info, e.source, nth) {
            when (e.kind) {
                EmbedKind.Formula, EmbedKind.Math -> if (formulaAt != null) {
                    Box(Modifier.offset { formulaAt }) { book.Draw(e.source, inLine = e.kind == EmbedKind.Formula) }
                }
                else -> Box(
                    Modifier
                        .offset { IntOffset(0, (rect.top + gap).toInt()) }
                        .width(with(density) { rect.width.toDp() })
                        .onSizeChanged { sizes.drawnAt(e, it.height) },
                ) {
                    if (e.kind == EmbedKind.Task) NoteTaskBlock(tasks?.tasks?.get(e.info), e.source, h) else DiagramBlock(e.source, h)
                }
            }
        }
    }
}

/** What the parts of a note that take their own taps ask of its text. */
internal class LiveHost(
    val table: TableHost,
    /** The picture [Embed] selected, or as wide as that percent of the page. */
    val select: (Embed) -> Unit,
    val resize: (Embed, Int) -> Unit,
    val copy: (String) -> Unit,
    /** The callout that starts at that place closed, or opened. */
    val fold: (Int, Boolean) -> Unit,
)

/**
 * What [live] has over its text that takes taps, between [from] and [to] of [layout]: the tables, written in their cells
 * ([cell], the one with the cursor), the pictures ([selected], the one the cursor is on), a code block's language and
 * its Copy, and the icon of a callout, with what opens and closes it. It is over the text's field, not in it, so that a
 * finger held on a cell chooses its words. [rects] keeps where each table was: one whose text just changed stays there
 * until the text around it is laid out again.
 */
@Composable
internal fun LiveLayer(
    live: LiveMarkdown, layout: TextLayoutResult, from: Float, to: Float, sizes: EmbedSizes, embeds: EmbedActions,
    cell: Triple<Embed, TablePlace, Int>?, selected: Embed?, cellFocus: FocusRequester, host: LiveHost, rects: MutableMap<Int, Rect>,
) {
    val density = LocalDensity.current
    val h = embeds.h
    val gap = with(density) { GAP.toPx() }
    val md = remember { { s: String -> markdownText(s) } }
    val laid = layout.layoutInput.text.text == live.shown
    var nthTable = 0
    val seen = HashMap<String, Int>()
    live.embeds.forEach { e ->
        if (!e.drawn || !e.touchable) return@forEach
        if (e.kind == EmbedKind.Table) {
            val nth = nthTable++
            val rect = (embedRect(live, layout, e, sizes)?.also { rects[nth] = it } ?: rects[nth]) ?: return@forEach
            val written = cell?.takeIf { it.first.start == e.start }
            // the one being written stays, out of sight too: the keyboard is in it
            if (written == null && (rect.bottom < from || rect.top > to)) return@forEach
            key(EmbedKind.Table, nth) {
                TableCells(
                    remember(live.text, e.start, e.end) { WrittenTable(live.text, e.start, e.end) }, written?.second, written?.third ?: 0, h, md,
                    host.table.at(rect.top + gap),
                    cellFocus,
                    Modifier.offset { IntOffset(0, (rect.top + gap).toInt()) }.width(with(density) { rect.width.toDp() }).onSizeChanged { sizes.drawnAt(e, it.height) },
                )
            }
        } else {
            val nth = seen.getOrDefault(e.source, 0).also { seen[e.source] = it + 1 }
            val rect = embedRect(live, layout, e, sizes) ?: return@forEach
            if (rect.bottom < from || rect.top > to) return@forEach
            key(EmbedKind.Picture, e.source, nth) {
                Box(Modifier.offset { IntOffset(0, (rect.top + gap).toInt()) }.width(with(density) { rect.width.toDp() }).onSizeChanged { sizes.drawnAt(e, it.height) }) {
                    LivePicture(e.source, embeds.pictures[pictureName(e.info)], h, selected?.start == e.start, { host.select(e) }) { host.resize(e, it) }
                }
            }
        }
    }
    if (!laid) return
    val length = layout.layoutInput.text.length

    /** The line drawn with place [at] of the text, when it is in sight. */
    fun lineOf(at: Int): Rect? {
        val line = layout.getLineForOffset(live.toShown(at).coerceIn(0, length))
        val rect = Rect(0f, layout.getLineTop(line), layout.size.width.toFloat(), layout.getLineBottom(line))
        return rect.takeIf { it.bottom >= from && it.top <= to }
    }
    live.embeds.forEachIndexed { i, e ->
        if (e.kind != EmbedKind.Code || e.drawn) return@forEachIndexed
        val line = lineOf(e.start) ?: return@forEachIndexed
        // its language in the place of the fence out of sight, its Copy at the end of that line
        val fence = live.spans.any { it.look == LiveMarkdown.Look.Hidden && it.start == e.start }
        key("code", i) {
            Row(
                Modifier.offset { IntOffset(0, line.top.toInt()) }.fillMaxWidth().height(with(density) { line.height.toDp() }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (fence) e.info else "", color = h.fg.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { host.copy(e.source) }
                        .semantics { contentDescription = "Copy code" },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Copy, null, tint = h.fg.copy(alpha = 0.7f), modifier = Modifier.size(16.dp)) }
            }
        }
    }
    live.callouts.forEachIndexed { i, c ->
        val line = lineOf(c.start) ?: return@forEachIndexed
        val (tone, icon) = calloutLook(c.box.kind)
        key("callout", i) {
            val y = with(density) { (line.top + (line.height - 18.dp.toPx()) / 2).toInt() }
            if (!c.written) Icon(icon, null, tint = tone.accent, modifier = Modifier.offset { IntOffset(0, y) }.size(18.dp))
            if (c.box.fold != null && c.box.to > c.box.from) Box(
                Modifier
                    .offset { IntOffset((layout.layoutInput.constraints.maxWidth - 32.dp.toPx()).toInt(), (line.top + (line.height - 32.dp.toPx()) / 2).toInt()) }
                    .size(32.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { host.fold(c.start, !c.folded) }
                    .semantics { contentDescription = if (c.folded) "Open the callout" else "Close the callout" },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.ChevronDown, null, tint = tone.accent, modifier = Modifier.size(16.dp).rotate(if (c.folded) 0f else 180f)) }
        }
    }
}

/** The room over a block drawn whole, apart from the text. */
private val GAP = 5.dp

/** Copies a text to the phone's clipboard, saying so. */
@Composable
internal fun rememberCopier(): (String) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val messages = me.pallino.ui.common.LocalMessages.current
    return remember(context, messages) {
        { text ->
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("Code", text))
            messages?.show("Copied")
        }
    }
}
