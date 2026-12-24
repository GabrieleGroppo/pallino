package me.pallino.ui.spaces

import androidx.compose.ui.graphics.vector.PathNode
import kotlin.math.cos
import kotlin.math.sin

/** A simplified Rotaract wheel. Twelve broad teeth keep the rim legible at 16 dp. */
internal fun rotaractWheel(): SpaceShapes.SpaceShape {
    fun point(radius: Double, degrees: Double): PathNode.LineTo {
        val angle = Math.toRadians(degrees)
        return PathNode.LineTo(12f + (radius * cos(angle)).toFloat(), 12f + (radius * sin(angle)).toFloat())
    }

    val rim = buildList {
        val start = point(10.0, -9.0)
        add(PathNode.MoveTo(start.x, start.y))
        repeat(12) {
            val a = it * 30.0
            add(point(11.9, a - 6))
            add(point(11.9, a + 6))
            add(point(10.0, a + 9))
            add(point(10.0, a + 21))
        }
        add(PathNode.Close)
    }
    val centre = listOf(
        PathNode.MoveTo(12f, 4f),
        PathNode.ArcTo(8f, 8f, 0f, false, true, 12f, 20f),
        PathNode.ArcTo(8f, 8f, 0f, false, true, 12f, 4f),
        PathNode.Close,
    )
    return SpaceShapes.SpaceShape(rim, centre)
}
