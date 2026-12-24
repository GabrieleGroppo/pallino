package me.pallino.ui.spaces

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star

/**
 * Each space's own shape, after Material 3 Expressive's shapes for emphasis: one for each colour a space can have, so
 * with the colour it tells the spaces apart at a glance and stays the same wherever the space is in the list.
 */
internal object SpaceShapes {
    /** A checkbox needs a solid centre under its tick, even when the icon has cutouts. */
    class SpaceShape(path: List<PathNode>, holes: List<PathNode> = emptyList()) {
        val solid = icon().addPath(path, fill = black).build()
        val fill = if (holes.isEmpty()) solid else icon().addPath(path + holes, pathFillType = PathFillType.EvenOdd, fill = black).build()
        val outline = if (holes.isNotEmpty()) fill else
            icon().addPath(path, stroke = black, strokeLineWidth = 1.6f, strokeLineJoin = StrokeJoin.Round).build()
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

    private fun polygon(make: () -> RoundedPolygon) = lazy { SpaceShape(pathOf(make())) }

    // In palette order.
    private val shapes = listOf(
        // a cookie: nine soft scallops
        polygon { star(9, 0.8f, 0.5f) },
        // four soft leaves
        polygon { star(4, 0.42f, 0.36f) },
        // Rotaract wheel
        lazy { rotaractWheel() },
        // a sun: eight soft points
        polygon { star(8, 0.76f, 0.14f) },
        // a gem: a rounded diamond, taller than wide
        polygon { RoundedPolygon(floatArrayOf(0f, 0.5f, 0.5f, 0.1f, 1f, 0.5f, 0.5f, 0.9f), rounding = CornerRounding(0.2f)) },
        // a soft pentagon
        polygon { RoundedPolygon(numVertices = 5, rounding = CornerRounding(0.28f)) },
        // a soft triangle
        polygon { RoundedPolygon(numVertices = 3, rounding = CornerRounding(0.3f)) },
        // a soft square
        polygon { RoundedPolygon(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), rounding = CornerRounding(0.32f)) },
    )

    // Restored spaces beyond the eight picker colours also have a stable shape.
    private val extra = List(8) { i -> polygon { star(5 + i, 0.63f, 0.32f) } }

    fun of(palette: Int): SpaceShape = (shapes.getOrNull(palette) ?: extra[palette.mod(extra.size)]).value
}
