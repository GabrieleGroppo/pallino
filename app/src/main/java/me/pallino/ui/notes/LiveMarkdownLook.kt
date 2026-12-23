package me.pallino.ui.notes

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.LiveMarkdown.Kind
import me.pallino.logic.notes.LiveMarkdown.Look
import me.pallino.ui.theme.CODE_AS_WRITTEN
import me.pallino.ui.theme.CodeFamily

/** The colours a note's Markdown is rendered in as it is written: its [text]'s, and the [paper] it is written on. */
internal data class MarkdownInk(val text: Color, val paper: Color)

/**
 * A note's text drawn as [LiveMarkdown] renders it, with the lines [revealed] as they are written: [live] is that
 * text read already, read again if the field draws another one.
 */
internal class LiveMarkdownLook(
    private val live: LiveMarkdown,
    private val revealed: IntRange?,
    private val ink: MarkdownInk,
    /** How much wider than the character kept for it a formula drawn whole is; none: nothing is drawn whole. */
    private val formulaScale: ((LiveMarkdown.Embed) -> Float?)? = null,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val l = if (text.text == live.text) live else LiveMarkdown.of(text.text, revealed)
        return TransformedText(
            styled(l, ink, formulaScale),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = l.toShown(offset)
                override fun transformedToOriginal(offset: Int) = l.toWritten(offset)
            },
        )
    }
}

/** [live]'s text drawn with its styles: the lines' first (a heading's size), then the words'. */
private fun styled(live: LiveMarkdown, ink: MarkdownInk, formulaScale: ((LiveMarkdown.Embed) -> Float?)?): AnnotatedString {
    val b = AnnotatedString.Builder(live.shown)
    fun add(style: SpanStyle, start: Int, end: Int) {
        val s = live.toShown(start)
        val e = live.toShown(end)
        if (s < e) b.addStyle(style, s, e)
    }
    val code = SpanStyle(fontFamily = CodeFamily, fontFeatureSettings = CODE_AS_WRITTEN, fontSize = 15.sp)
    live.lines.forEach { line ->
        when (line.kind) {
            Kind.H1, Kind.H2, Kind.H3, Kind.H4 -> {
                val style = when (line.kind) {
                    Kind.H1 -> NoteText.h1
                    Kind.H2 -> NoteText.h2
                    Kind.H3 -> NoteText.h3
                    else -> NoteText.h4
                }
                add(
                    SpanStyle(
                        fontSize = style.fontSize, fontWeight = style.fontWeight, letterSpacing = style.letterSpacing,
                        color = if (line.kind == Kind.H4) ink.text.copy(alpha = 0.8f) else Color.Unspecified,
                    ),
                    line.start, line.end,
                )
                // in the text's line height: a ParagraphStyle of its own would break the line once more, before or
                // after it (Compose's paragraphs end where their styles do, and at a "\n" too)
            }
            Kind.Code, Kind.Fence, Kind.Table -> add(code, line.start, line.end)
            Kind.Quote -> line.callout?.let { kind ->
                val tone = calloutLook(kind).first
                add(if (line.calloutTitle) SpanStyle(color = tone.accent, fontWeight = FontWeight.Bold) else SpanStyle(color = tone.text), line.start, line.end)
            }
            Kind.Rule, Kind.Todo -> {}
        }
    }
    live.spans.forEach { span -> add(lookOf(span.look, ink), span.start, span.end) }
    // a formula drawn whole: the character kept for it as wide as the formula
    if (formulaScale != null) live.embeds.forEach { e ->
        if (!e.drawn || e.block) return@forEach
        val scale = formulaScale(e) ?: return@forEach
        val r = live.shownRange(e)
        if (!r.isEmpty()) b.addStyle(SpanStyle(textGeometricTransform = TextGeometricTransform(scaleX = scale)), r.first, r.last + 1)
    }
    return b.toAnnotatedString()
}

private fun lookOf(look: Look, ink: MarkdownInk): SpanStyle = when (look) {
    Look.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
    Look.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
    Look.Underline, Look.Link -> SpanStyle(textDecoration = TextDecoration.Underline)
    Look.Strike -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    Look.Highlight -> SpanStyle(background = HighlightBg, color = HighlightInk)
    Look.Code -> SpanStyle(fontFamily = CodeFamily, fontFeatureSettings = CODE_AS_WRITTEN, background = TagBg)
    Look.Tag -> SpanStyle(fontWeight = FontWeight.Bold, background = TagBg)
    Look.Quote -> SpanStyle(color = ink.text.copy(alpha = 0.85f))
    Look.Done -> SpanStyle(color = ink.text.copy(alpha = 0.6f), textDecoration = TextDecoration.LineThrough)
    Look.Faint -> SpanStyle(color = ink.text.copy(alpha = 0.55f))
    Look.Mark -> SpanStyle(color = ink.text.copy(alpha = 0.38f))
}

/** Whether [layout] is of [live]'s text, and so can be measured for it. */
private fun TextLayoutResult.isOf(live: LiveMarkdown) = layoutInput.text.text == live.shown

/** The top and bottom, in [layout], of [line], all of it when it is long and takes several. */
private fun span(layout: TextLayoutResult, live: LiveMarkdown, line: LiveMarkdown.Line): Pair<Float, Float> {
    val first = layout.getLineForOffset(live.toShown(line.start))
    val last = layout.getLineForOffset(live.toShown(line.end))
    return layout.getLineTop(first) to layout.getLineBottom(last)
}

/**
 * What [live] draws besides its text, under it: a code block's background, a rule's line across, a quote's bars, a
 * to-do's box. Not on the revealed lines, which show their marks.
 */
internal fun DrawScope.drawLiveMarkdown(live: LiveMarkdown, layout: TextLayoutResult, ink: MarkdownInk) {
    if (!layout.isOf(live)) return
    val corner = CornerRadius(8.dp.toPx())
    val pad = 8.dp.toPx()
    // a code block, its fences too, on one round box
    var block: Pair<Float, Float>? = null
    var blockEnd = -2
    fun drawBlock() = block?.let { (top, bottom) ->
        drawRoundRect(ink.text.copy(alpha = 0.06f), Offset(-pad, top), Size(size.width + 2 * pad, bottom - top), corner)
    }
    live.lines.forEach { line ->
        if (line.kind != Kind.Code && line.kind != Kind.Fence) return@forEach
        val (top, bottom) = span(layout, live, line)
        block = if (line.index == blockEnd + 1 && block != null) block!!.first to bottom else {
            drawBlock()
            top to bottom
        }
        blockEnd = line.index
    }
    drawBlock()
    // a callout on a box in its kind's colour, with an edge, as the preview has it; the same while it is written
    var i = 0
    while (i < live.lines.size) {
        val first = live.lines[i++]
        val tone = first.callout?.let { calloutLook(it).first } ?: continue
        var last = first
        while (i < live.lines.size && live.lines[i].let { it.callout != null && !it.calloutTitle && it.index == last.index + 1 }) last = live.lines[i++]
        val top = span(layout, live, first).first
        val height = span(layout, live, last).second - top
        val box = Path().apply { addRoundRect(RoundRect(-pad, top, size.width + pad, top + height, corner)) }
        clipPath(box) {
            drawRect(tone.bg, Offset(-pad, top), Size(size.width + 2 * pad, height))
            drawRect(tone.accent, Offset(-pad, top), Size(4.dp.toPx(), height))
        }
    }
    live.lines.forEach { line ->
        if (line.revealed) return@forEach
        when (line.kind) {
            Kind.Rule -> {
                val (top, bottom) = span(layout, live, line)
                val y = (top + bottom) / 2
                drawLine(ink.text.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            Kind.Quote -> {
                val (top, bottom) = span(layout, live, line)
                val w = 3.dp.toPx()
                // a callout's first ">" is its box's edge
                line.at.drop(if (line.callout != null) 1 else 0).forEach { at ->
                    val x = layout.getHorizontalPosition(live.toShown(at), true)
                    drawRoundRect(ink.text.copy(alpha = 0.45f), Offset(x, top), Size(w, bottom - top), CornerRadius(w / 2))
                }
            }
            Kind.Todo -> {
                val box = todoBox(live, layout, line, this) ?: return@forEach
                val r = CornerRadius(box.width * 0.28f)
                val stroke = 2.dp.toPx()
                if (line.done) {
                    drawRoundRect(ink.text, box.topLeft, box.size, r)
                    val tick = Path().apply {
                        moveTo(box.left + box.width * 0.26f, box.top + box.height * 0.52f)
                        lineTo(box.left + box.width * 0.44f, box.top + box.height * 0.70f)
                        lineTo(box.left + box.width * 0.76f, box.top + box.height * 0.33f)
                    }
                    drawPath(tick, ink.paper, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    val inset = stroke / 2
                    drawRoundRect(
                        ink.text, Offset(box.left + inset, box.top + inset), Size(box.width - stroke, box.height - stroke), r,
                        style = Stroke(stroke),
                    )
                }
            }
            else -> {}
        }
    }
}

/** Where [line]'s box is drawn in [layout]: in the room its "- [ ]" leaves, as high as its words' letters. */
private fun todoBox(live: LiveMarkdown, layout: TextLayoutResult, line: LiveMarkdown.Line, density: Density): Rect? {
    val at = line.at.firstOrNull() ?: return null
    val s = live.toShown(at)
    if (s + 1 > layout.layoutInput.text.length) return null
    val left = layout.getHorizontalPosition(s, true)
    val right = layout.getHorizontalPosition(s + 1, true)
    val side = minOf(right - left, with(density) { 18.dp.toPx() })
    val baseline = layout.getLineBaseline(layout.getLineForOffset(s))
    val centreY = baseline - side * 0.36f
    val x = left + (right - left - side) / 2
    return Rect(x, centreY - side / 2, x + side, centreY + side / 2)
}

/** The to-do whose box is at [position] of [layout], a finger's width around it, or null. */
internal fun todoAt(live: LiveMarkdown, layout: TextLayoutResult, position: Offset, density: Density): LiveMarkdown.Line? {
    if (!layout.isOf(live)) return null
    val slop = with(density) { 10.dp.toPx() }
    return live.lines.firstOrNull { line ->
        line.kind == Kind.Todo && !line.revealed && todoBox(live, layout, line, density)?.inflate(slop)?.contains(position) == true
    }
}
