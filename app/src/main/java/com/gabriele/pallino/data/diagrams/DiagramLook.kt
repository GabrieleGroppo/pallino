package com.gabriele.pallino.data.diagrams

/**
 * The colours a diagram is drawn in, as opaque ARGB: [ink] for text and lines, [fill] for its shapes, [paper] for what
 * is behind it (the diagram itself is transparent, it covers the paper only under the labels on lines), [accent] for
 * the first of the colours that tell slices and branches apart. The screens give the ones of the page it is on.
 */
data class DiagramLook(val ink: Int, val fill: Int, val paper: Int, val accent: Int) {
    companion object {
        /** Black on white, for a print. */
        val Print = DiagramLook(ink = 0xFF111111.toInt(), fill = 0xFFF0F0F0.toInt(), paper = 0xFFFFFFFF.toInt(), accent = 0xFF6B8EC9.toInt())
    }
}
