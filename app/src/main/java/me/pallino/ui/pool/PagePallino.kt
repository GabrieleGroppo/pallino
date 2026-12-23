package me.pallino.ui.pool

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.pallino.ui.common.Mascot
import me.pallino.ui.common.MascotPaths
import me.pallino.ui.theme.Ink

/** Pallino with page [page] of [PoolPages] in mind, at its top: what is over the head says which one it is, also read aloud. */
@Composable
internal fun PageMark(page: Int, tint: Color = Ink.Text) {
    val paths = remember { PageMarkPaths() }
    val paper = Ink.Surface
    Canvas(Modifier.size(42.dp).semantics { contentDescription = pageName(page); role = Role.Image }) {
        // the half of the icon's 120 × 120 box that he and the thought are in
        inBox(Offset(BOX_X, BOX_Y), BOX) {
            for (x in SMALL) drawCircle(Mascot.Head, 3.6f, Offset(x, 62f))
            drawThought(page, tint, paper, paths)
            drawHead(page, paths)
        }
    }
}

/** What is over Pallino's head on page [page], alone and [side] wide: the same sign, where there is no room for him. */
@Composable
internal fun PageSign(page: Int, tint: Color, side: Dp, modifier: Modifier = Modifier) {
    val paths = remember { PageMarkPaths() }
    val paper = Ink.Surface
    Canvas(modifier.size(side)) { inBox(Offset(THOUGHT_X - SIGN / 2, THOUGHT_Y - SIGN / 2), SIGN) { drawThought(page, tint, paper, paths) } }
}

/** What is drawn in the units of the mascot's box, of which the square [from], [side] wide, fills this canvas. */
private inline fun DrawScope.inBox(from: Offset, side: Float, draw: DrawScope.() -> Unit) {
    val u = size.minDimension / side
    withTransform({
        scale(u, u, pivot = Offset.Zero)
        translate(-from.x, -from.y)
    }, draw)
}

private const val BOX_X = 27f
private const val BOX_Y = 36f
private const val BOX = 66f
private const val THOUGHT_X = 60f
private const val THOUGHT_Y = 52.5f
private const val SIGN = 32f
/** The small thoughts at the sides of the one that matters. */
private val SMALL = floatArrayOf(37f, 83f)
private val EYES = floatArrayOf(50f, 70f)
private val CHEEKS = floatArrayOf(41.5f, 78.5f)

private fun rounded(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val CheckStroke = rounded(5.5f)
private val ClockStroke = rounded(4.4f)
private val HandStroke = rounded(3.8f)
private val PencilStroke = rounded(2.4f)
private val EyeStroke = rounded(3f)
private val SmileStroke = rounded(2.8f)

/** What Pallino and his thoughts are drawn with, made once. */
private class PageMarkPaths {
    val head = MascotPaths().head
    val check = Path().apply { moveTo(47f, 54f); lineTo(56f, 63f); lineTo(74f, 43f) }
    val hands = Path().apply { moveTo(60f, 45.5f); lineTo(60f, 53f); lineTo(65f, 55.5f) }
    /** Upright around the origin, its tip down. */
    val pencil = Path().apply { moveTo(-4.6f, -15.5f); lineTo(4.6f, -15.5f); lineTo(4.6f, 7.5f); lineTo(0f, 15.7f); lineTo(-4.6f, 7.5f); close() }
    val smile = Path().apply { moveTo(55f, 91.5f); quadraticTo(60f, 96f, 65f, 91.5f) }
    val laugh = Path().apply {
        moveTo(54f, 89.5f)
        quadraticTo(60f, 90.5f, 66f, 89.5f)
        quadraticTo(65f, 97f, 60f, 97f)
        quadraticTo(55f, 97f, 54f, 89.5f)
        close()
    }
    /** Eyes shut with joy. */
    val arches = Path().apply {
        for (x in EYES) { moveTo(x - 4.6f, 83f); quadraticTo(x, 75.5f, x + 4.6f, 83f) }
    }
}

/** The hours for Timeline, a tick for Tasks, a pencil for Notes. */
private fun DrawScope.drawThought(page: Int, ink: Color, paper: Color, paths: PageMarkPaths) {
    when (page) {
        PoolPages.TIMELINE -> {
            drawCircle(ink, 13f, Offset(THOUGHT_X, THOUGHT_Y), style = ClockStroke)
            drawPath(paths.hands, ink, style = HandStroke)
        }
        PoolPages.TASKS -> drawPath(paths.check, ink, style = CheckStroke)
        else -> withTransform({
            translate(THOUGHT_X, THOUGHT_Y - 0.5f)
            rotate(45f, Offset.Zero)
        }) {
            drawPath(paths.pencil, ink)
            drawPath(paths.pencil, ink, style = PencilStroke)
            // the rubber's band, and where the wood begins
            drawLine(paper, Offset(-6f, -8.5f), Offset(6f, -8.5f), 2.4f)
            drawLine(paper, Offset(-6f, 7.5f), Offset(6f, 7.5f), 2f)
        }
    }
}

/** His face, larger than the mascot's so as to be seen so small: he looks up at the hour, is glad of what is done, and smiles at the pencil. */
private fun DrawScope.drawHead(page: Int, paths: PageMarkPaths) {
    drawPath(paths.head, Mascot.Head)
    clipPath(paths.head) {
        drawRect(Mascot.Shade, Offset(31f, 73f), Size(58f, 29f))
        drawCircle(Mascot.Head, 28f, Offset(58f, 69.4f))
        drawRect(Mascot.Light, Offset(31f, 73f), Size(58f, 1.73f), alpha = 0.75f)
    }
    for (x in CHEEKS) drawOval(Mascot.Blush, Offset(x - 4f, 86.9f), Size(8f, 5.4f), alpha = 0.6f)
    if (page == PoolPages.TASKS) {
        drawPath(paths.arches, Mascot.Night, style = EyeStroke)
        drawPath(paths.laugh, Mascot.Night)
        return
    }
    val aside = 1.5f
    for (x in EYES) {
        drawOval(Mascot.Night, Offset(x + aside - 4f, 74.9f), Size(8f, 9.4f))
        drawCircle(Mascot.Dot, 1.5f, Offset(x + aside + 1.3f, 77.9f))
    }
    if (page == PoolPages.TIMELINE) drawOval(Mascot.Night, Offset(57.1f, 89.2f), Size(5.8f, 6.6f)) else drawPath(paths.smile, Mascot.Night, style = SmileStroke)
}
