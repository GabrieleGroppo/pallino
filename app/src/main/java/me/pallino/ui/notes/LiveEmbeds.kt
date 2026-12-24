package me.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.LiveMarkdown.Embed
import me.pallino.logic.notes.LiveMarkdown.EmbedKind
import me.pallino.data.attachments.Picture
import me.pallino.logic.notes.IMAGE_DIR
import me.pallino.logic.notes.unescapeCaption
import me.pallino.ui.theme.Header
import kotlin.math.abs
import kotlin.math.ceil

/**
 * What a note's page does with what its text draws whole (a task, a picture), on [h]: the picture selected in it
 * ([selection]) and how it is made narrower or wider ([resize], with where it starts and the new width in percent), the
 * [sizes] of the pictures. [only] these are drawn whole, the others as they are written.
 */
internal class EmbedActions(
    val h: Header, val selection: PictureSelection, val resize: (Int, Int) -> Unit,
    val sizes: Map<String, Picture> = emptyMap(), val only: Set<EmbedKind> = EmbedKind.entries.toSet(),
)

/**
 * How high the tasks and pictures drawn whole are: the tasks as they were drawn, the pictures by their sizes. What isn't
 * known yet keeps its room by a guess. [version] changes when what is known does, for the text to be drawn again.
 */
@Stable
internal class EmbedSizes(
    private val density: Density, private val lineHeight: Float,
    /** The width of the page's text, in pixels, as far as it is known. */
    private var page: Float,
    /** How high a caption is on a page that wide. */
    private val captionHeight: (String, Float) -> Float,
) {
    var version by mutableIntStateOf(0)
        private set

    /** The picture being made narrower or wider, by where it starts, and its width now, in percent: not written yet. */
    var resizing by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** The pictures' width over their height, by path. */
    private val ratios = HashMap<String, Float>()
    /** Whether the text shows pictures: only then their sizes draw it again. */
    private var showsPictures = false

    fun widthOf(e: Embed): Int = resizing?.takeIf { it.first == e.start }?.second ?: e.width
    fun ratioOf(path: String): Float = ratios[path] ?: UNKNOWN_RATIO

    /** How high the picture [e] is drawn, its caption too. */
    private fun pictureHeight(e: Embed): Float = with(density) {
        val caption = unescapeCaption(e.source)
        page * widthOf(e) / 100f / ratioOf(e.info) + PicturePad.toPx() * 2 +
            if (caption.isBlank()) 0f else CaptionGap.toPx() + captionHeight(caption, page)
    }

    /** [e] is being made [width] percent wide; null: no longer. */
    fun resize(e: Embed, width: Int?) {
        val before = lines(pictureHeight(e))
        resizing = width?.let { e.start to it }
        if (lines(pictureHeight(e)) != before) version++
    }

    /** What is known of the page: its width, and its pictures' sizes. */
    fun know(page: Float, pictures: Map<String, Picture>) {
        var changed = page > 0 && page != this.page
        if (changed) this.page = page
        pictures.forEach { (file, p) -> p.ratio?.let { if (ratios.put("$IMAGE_DIR/$file", it) != it) changed = true } }
        if (changed && showsPictures) version++
    }

    /** The picture at [path] was read, and is [ratio] as wide as it is high. */
    fun read(path: String, ratio: Float) {
        if (abs(ratioOf(path) - ratio) < 0.01f) return
        ratios[path] = ratio
        version++
    }

    /** Where the picture [e] is in [block], the room it has: in the middle, without its caption. */
    fun pictureRect(e: Embed, block: Rect): Rect = with(density) {
        val w = block.width * widthOf(e) / 100f
        val top = block.top + BlockGap.toPx() + PicturePad.toPx()
        Rect(block.center.x - w / 2, top, block.center.x + w / 2, top + w / ratioOf(e.info))
    }

    /** The heights the tasks were drawn at, by their id. */
    private val drawn = HashMap<String, Int>()

    /** The room above and below a block, apart from the text around it. */
    private val gap = with(density) { 10.dp.toPx() }

    /** [height] in lines of the text, with a little room around. */
    private fun lines(height: Float) = maxOf(1, ceil((height + gap) / lineHeight).toInt())

    /** The lines to keep for [e], as [LiveMarkdown.of] asks. */
    fun room(e: Embed): Int = when (e.kind) {
        EmbedKind.Picture -> {
            showsPictures = true
            lines(pictureHeight(e))
        }
        EmbedKind.Task -> lines((drawn[e.info] ?: with(density) { 56.dp.roundToPx() }).toFloat())
    }

    /** The task [e] was drawn [height] pixels high: if that is not the room it has, the text is drawn again. */
    fun drawnAt(e: Embed, height: Int) {
        val before = drawn[e.info]
        if (before != null && abs(before - height) <= 1) return
        val room = room(e)
        drawn[e.info] = height
        if (room(e) != room) version++
    }
}

/** The room over a block drawn whole. */
private val BlockGap = 5.dp

/** Where [e] is drawn in [layout]: across the room the text has, not only its longest line. */
internal fun embedRect(live: LiveMarkdown, layout: TextLayoutResult, e: Embed): Rect? {
    if (layout.layoutInput.text.text != live.shown) return null
    val r = live.shownRange(e)
    if (r.isEmpty() || r.last >= layout.layoutInput.text.length) return null
    val width = layout.layoutInput.constraints.let { if (it.hasBoundedWidth) it.maxWidth else layout.size.width }
    return Rect(0f, layout.getLineTop(layout.getLineForOffset(r.first)), width.toFloat(), layout.getLineBottom(layout.getLineForOffset(r.last)))
}

/** The task or picture drawn whole at [position] of [layout]. */
internal fun embedAt(live: LiveMarkdown, layout: TextLayoutResult, position: Offset, density: Density): Embed? {
    if (layout.layoutInput.text.text != live.shown) return null
    val line = layout.getLineForVerticalPosition(position.y)
    val at = live.toWritten(layout.getLineStart(line))
    val atEnd = live.toWritten(layout.getLineEnd(line))
    val slop = with(density) { 6.dp.toPx() }
    return live.embeds.firstOrNull { e ->
        e.drawn && e.start <= atEnd && e.end >= at && embedRect(live, layout, e)?.inflate(slop)?.contains(position) == true
    }
}

/**
 * The tasks and pictures of [live] between [from] and [to] (pixels of [layout]), over the text, in the room it keeps for
 * them. They take no taps: the text's field hands them on ([embedAt]).
 */
@Composable
internal fun EmbedLayer(live: LiveMarkdown, layout: TextLayoutResult, from: Float, to: Float, sizes: EmbedSizes, actions: EmbedActions) {
    val h = actions.h
    if (layout.layoutInput.text.text != live.shown) return
    val density = LocalDensity.current
    val gap = with(density) { BlockGap.toPx() }
    val tasks = LocalNoteTasks.current
    // each part known by what it is and how many alike come before it, not by where it is: writing above it moves it,
    // and it stays the same, drawn, rather than made again
    val seen = HashMap<Triple<EmbedKind, String, String>, Int>()
    live.embeds.forEach { e ->
        val same = Triple(e.kind, e.info, e.source)
        val nth = seen.getOrDefault(same, 0).also { seen[same] = it + 1 }
        if (!e.drawn) return@forEach
        val rect = embedRect(live, layout, e) ?: return@forEach
        if (rect.bottom < from || rect.top > to) return@forEach
        key(e.kind, e.info, e.source, nth) {
            val place = Modifier.offset { IntOffset(0, (rect.top + gap).toInt()) }.width(with(density) { rect.width.toDp() })
            when (e.kind) {
                EmbedKind.Picture -> {
                    Box(place) {
                        NotePicture(
                            e.info, unescapeCaption(e.source), actions.sizes[pictureName(e.info)], h.fg, sizes.widthOf(e), sizes.ratioOf(e.info),
                            onRatio = { sizes.read(e.info, it) },
                        )
                    }
                    if (actions.selection.at == e.start) PictureHandles(sizes.pictureRect(e, rect), sizes.widthOf(e), sizes.resizing != null, h) {
                        actions.resize(e.start, it)
                    }
                }
                EmbedKind.Task -> Box(place.onSizeChanged { sizes.drawnAt(e, it.height) }) { NoteTaskBlock(tasks?.tasks?.get(e.info), e.source, h, space = tasks?.spaceOf(e.info)) }
            }
        }
    }
}
