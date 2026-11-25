package com.gabriele.pallino.data.diagrams

import java.io.File

/** What drawing a diagram gave. */
sealed interface DiagramResult {
    /**
     * A PNG of it in [file]: [width] × [height] is its size as drawn, in dp (CSS pixels), the PNG holding more pixels
     * than that for a sharp picture.
     */
    data class Drawn(val file: File, val width: Int, val height: Int) : DiagramResult

    /** It couldn't be drawn: [reason], the first words of what the engine said ("Parse error on line 3: …"). */
    data class Failed(val reason: String) : DiagramResult
}
