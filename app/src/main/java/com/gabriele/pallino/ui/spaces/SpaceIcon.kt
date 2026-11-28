package com.gabriele.pallino.ui.spaces

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.main

/**
 * Each space's own shape, after Material 3 Expressive's shapes for emphasis: one for each colour a space can have, so
 * with the colour it tells the spaces apart at a glance and stays the same wherever the space is in the list.
 */
internal object SpaceShapes {
    /** A space's shape as an icon: [fill] all of it, [outline] its edge alone, each made the first time it is drawn. */
    class SpaceShape(polygon: () -> RoundedPolygon) {
        private val path by lazy(LazyThreadSafetyMode.NONE) { pathOf(polygon()) }
        val fill: ImageVector by lazy(LazyThreadSafetyMode.NONE) { icon().addPath(path, fill = black).build() }
        val outline: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
            icon().addPath(path, stroke = black, strokeLineWidth = 1.6f, strokeLineJoin = StrokeJoin.Round).build()
        }
    }

    private const val VIEWPORT = 24f

    /** Left around the shape, for the half of its outline outside it. */
    private const val MARGIN = 1f

    private fun star(points: Int, inner: Float, rounding: Float): RoundedPolygon =
        RoundedPolygon.star(numVerticesPerRadius = points, innerRadius = inner, rounding = CornerRounding(rounding))

    private val black = SolidColor(Color.Black)

    private fun icon() = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = VIEWPORT, viewportHeight = VIEWPORT)

    /** [polygon] filling an icon, turned to stand on its base: the library starts a shape from its right. */
    private fun pathOf(polygon: RoundedPolygon): List<PathNode> {
        val cubics = polygon.normalized().cubics
        val side = VIEWPORT - 2 * MARGIN
        fun x(py: Float) = MARGIN + py * side
        fun y(px: Float) = MARGIN + (1f - px) * side
        return buildList {
            add(PathNode.MoveTo(x(cubics.first().anchor0Y), y(cubics.first().anchor0X)))
            cubics.forEach { c ->
                add(PathNode.CurveTo(x(c.control0Y), y(c.control0X), x(c.control1Y), y(c.control1X), x(c.anchor1Y), y(c.anchor1X)))
            }
            add(PathNode.Close)
        }
    }

    // in the order of the palettes
    private val shapes: List<SpaceShape> = listOf<() -> RoundedPolygon>(
        // a cookie: nine soft scallops
        { star(9, 0.8f, 0.5f) },
        // four soft leaves
        { star(4, 0.42f, 0.36f) },
        // a soft pentagon
        { RoundedPolygon(numVertices = 5, rounding = CornerRounding(0.28f)) },
        // a sun: eight soft points
        { star(8, 0.76f, 0.14f) },
        // a gem: a rounded diamond, taller than wide
        { RoundedPolygon(floatArrayOf(0f, 0.5f, 0.5f, 0.1f, 1f, 0.5f, 0.5f, 0.9f), rounding = CornerRounding(0.2f)) },
        // six soft petals
        { star(6, 0.66f, 0.36f) },
        // a soft triangle
        { RoundedPolygon(numVertices = 3, rounding = CornerRounding(0.3f)) },
        // a soft square
        { RoundedPolygon(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), rounding = CornerRounding(0.32f)) },
    ).map(::SpaceShape)

    /** The shape of the spaces in the colour [palette]. */
    fun of(palette: Int): SpaceShape = shapes[palette.mod(shapes.size)]
}

/** How far a space's icon turns once it is the one shown. */
private const val TURNED = 30f

/**
 * A space's icon on header [h]: its shape in its colour. The one shown ([on]) turns, and goes white on a header in its
 * own colour.
 */
@Composable
internal fun SpaceIcon(
    space: Space, on: Boolean, h: Header, modifier: Modifier = Modifier, size: Dp = 24.dp,
    /** On the grey (low colour, or the side menu in high colour), where the spaces' colours stand out already. */
    quiet: Boolean = Appearance.lowColour,
) {
    val shape = SpaceShapes.of(space.palette)
    val shown by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "space icon")
    val part = shown.coerceIn(0f, 1f)
    Box(modifier.size(size).graphicsLayer { rotationZ = TURNED * shown }) {
        Icon(shape.fill, null, tint = lerp(space.main, h.strong, part), modifier = Modifier.size(size))
        // on a coloured header the other spaces stand out with an outline; on the grey of low colour they do already
        if (!quiet) Icon(shape.outline, null, tint = h.line.copy(alpha = h.line.alpha * (1f - part)), modifier = Modifier.size(size))
    }
}

/** Every space together, on header [h]: a dot that goes through their colours. */
@Composable
internal fun AllSpacesIcon(spaces: List<Space>, h: Header, modifier: Modifier = Modifier, size: Dp = 22.dp, quiet: Boolean = Appearance.lowColour) {
    val colours = spaces.map { it.main }.distinct()
    val brush = remember(colours) { Brush.linearGradient(blended(byHue(colours))) }
    Canvas(modifier.size(size)) {
        drawCircle(brush)
        val ring = 1.6.dp.toPx()
        if (!quiet || colours.isEmpty()) drawCircle(h.line, radius = (this.size.minDimension - ring) / 2, style = Stroke(ring))
    }
}

/**
 * The background of "All spaces" in high and extra high colour: a gradient across the header through every space's
 * colour, in the order of their hues as [AllSpacesIcon] (as the frame of Pallino on the web), instead of the charcoal
 * or the wallpaper's colour of Material You; only the background, what is on it stays as on the charcoal. Null in low
 * colour, where the header stays grey, and without spaces.
 */
fun allSpacesBackground(spaces: List<Space>): Brush? {
    if (Appearance.lowColour || spaces.isEmpty()) return null
    return Brush.horizontalGradient(blended(byHue(spaces.map { it.main }.distinct())))
}

/** [colours] around the wheel, from the end of its widest gap: each next to the nearest, whatever the spaces' order. */
internal fun byHue(colours: List<Color>): List<Color> {
    if (colours.size < 2) return colours
    val hsv = FloatArray(3)
    val sorted = colours.map { c -> android.graphics.Color.colorToHSV(c.toArgb(), hsv).let { hsv[0] } to c }.sortedBy { it.first }
    val start = sorted.indices.maxBy { i -> if (i == 0) sorted[0].first + 360f - sorted.last().first else sorted[i].first - sorted[i - 1].first }
    return (sorted.drop(start) + sorted.take(start)).map { it.second }
}

/** The stops of a gradient through [colours], mixed as the eye does (a brush alone goes through grey); two at least. */
private fun blended(colours: List<Color>): List<Color> = when (colours.size) {
    0 -> listOf(Color.Transparent, Color.Transparent)
    1 -> listOf(colours[0], colours[0])
    else -> colours.zipWithNext().flatMap { (from, to) -> (0 until STEPS).map { lerp(from, to, it / STEPS.toFloat()) } } + colours.last()
}

private const val STEPS = 6
