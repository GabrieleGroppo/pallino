package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.notes.LiveMarkdown
import com.gabriele.pallino.logic.notes.LiveMarkdown.Embed
import com.gabriele.pallino.logic.notes.LiveMarkdown.EmbedKind
import com.gabriele.pallino.logic.notes.tableOf
import com.gabriele.pallino.ui.theme.Header
import kotlin.math.abs
import kotlin.math.ceil

/**
 * What a note's page gives its text for the parts drawn whole while it is written (code, diagrams, formulas,
 * tables): their look, on [h]; what a tap on one does ([open], its editor) and what its Copy does.
 */
internal class EmbedActions(val h: Header, val open: (Embed) -> Unit, val copy: (String) -> Unit)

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

    private fun key(e: Embed) = e.kind.name + "\u0000" + e.info + "\u0000" + e.source

    /** The room above and below a block, apart from the text around it. */
    private val gap = with(density) { 10.dp.toPx() }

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
                val rows = tableOf(e.source)?.let { it.rows.size + 1 } ?: 1
                (rows * 37).dp.roundToPx()
            }
            EmbedKind.Task -> 56.dp.roundToPx()
            else -> (e.source.count { it == '\n' } + 1).let { (it * 20).dp.roundToPx() + 20.dp.roundToPx() }
        }
    }

    /** The width kept for the formula [e], in pixels, once measured. */
    fun formulaWidth(e: Embed): Float? = book.size(e.source, inLine = true)?.width

    /** [e] was drawn [height] pixels high: if that is not the room it has, the text is drawn again. */
    fun drawnAt(e: Embed, height: Int) {
        val k = key(e)
        val before = drawn[k]
        if (before != null && abs(before - height) <= 1) return
        drawn[k] = height
        if (lines((before ?: guess(e)).toFloat()) != lines(height.toFloat())) version++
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

/** The part drawn whole at [position] of [layout], with whether the tap is on its Copy (a code block's corner). */
internal fun embedAt(live: LiveMarkdown, layout: TextLayoutResult, position: Offset, sizes: EmbedSizes, density: Density): Pair<Embed, Boolean>? {
    if (layout.layoutInput.text.text != live.shown) return null
    val line = layout.getLineForVerticalPosition(position.y)
    val at = live.toWritten(layout.getLineStart(line))
    val atEnd = live.toWritten(layout.getLineEnd(line))
    val slop = with(density) { 6.dp.toPx() }
    val e = live.embeds.firstOrNull { e ->
        e.drawn && e.start <= atEnd && e.end >= at && embedRect(live, layout, e, sizes)?.inflate(slop)?.contains(position) == true
    } ?: return null
    val rect = embedRect(live, layout, e, sizes) ?: return null
    val corner = with(density) { 48.dp.toPx() }
    val gap = with(density) { 5.dp.toPx() }
    val copy = e.kind == EmbedKind.Code && position.x >= rect.right - corner && position.y <= rect.top + gap + corner
    return e to copy
}

/**
 * The parts of [live] drawn whole between [from] and [to] (pixels of [layout]), over the text: in the room it keeps
 * for them, the block at its top, a formula on the line's baseline. They take no taps: the text's field hands them
 * on ([embedAt]).
 */
@Composable
internal fun EmbedLayer(
    live: LiveMarkdown, layout: TextLayoutResult, from: Float, to: Float, sizes: EmbedSizes, book: FormulaBook, h: Header,
) {
    if (layout.layoutInput.text.text != live.shown) return
    val density = LocalDensity.current
    val gap = with(density) { 5.dp.toPx() }
    val md = remember { { s: String -> markdownText(s) } }
    val tasks = LocalNoteTasks.current
    // each part known by what it is and how many alike come before it, not by where it is: writing above it moves it,
    // and it stays the same, drawn, rather than made again
    val seen = HashMap<Triple<EmbedKind, String, String>, Int>()
    live.embeds.forEach { e ->
        val same = Triple(e.kind, e.info, e.source)
        val nth = seen.getOrDefault(same, 0).also { seen[same] = it + 1 }
        if (!e.drawn) return@forEach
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
        if (!e.block || e.kind == EmbedKind.Math) {
            if (formulaAt != null) key(e.kind, e.info, e.source, nth) {
                Box(Modifier.offset { formulaAt }) { book.Draw(e.source, inLine = e.kind == EmbedKind.Formula) }
            }
            return@forEach
        }
        key(e.kind, e.info, e.source, nth) {
            when (e.kind) {
                else -> Box(
                    Modifier
                        .offset { IntOffset(0, (rect.top + gap).toInt()) }
                        .width(with(density) { rect.width.toDp() })
                        .onSizeChanged { sizes.drawnAt(e, it.height) },
                ) {
                    when (e.kind) {
                        EmbedKind.Task -> NoteTaskBlock(tasks?.tasks?.get(e.info), e.source, h)
                        EmbedKind.Code -> CodeBlock(e.source, h, copyShown = true)
                        EmbedKind.Diagram -> DiagramBlock(e.source, h)
                        else -> tableOf(e.source)?.let { TableBlock(it, h, md) }
                    }
                }
            }
        }
    }
}

/** Copies a text to the phone's clipboard, saying so. */
@Composable
internal fun rememberCopier(): (String) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val messages = com.gabriele.pallino.ui.common.LocalMessages.current
    return remember(context, messages) {
        { text ->
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("Code", text))
            messages?.show("Copied")
        }
    }
}
