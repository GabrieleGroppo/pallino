package com.gabriele.pallino.data.diagrams

/**
 * Draws the Mermaid diagrams of the notes (```mermaid), on the phone, without the network. A diagram drawn once in a
 * look is kept, so a note opens with it; what can't be drawn is said once per text.
 */
interface DiagramRenderer {
    /** What is known of [source] in [look] without drawing it: a diagram drawn already, or why it can't be; else null. */
    fun known(source: String, look: DiagramLook): DiagramResult?

    /** [source] drawn in [look]: from what is kept, or drawn now. Safe to call from the main thread. */
    suspend fun draw(source: String, look: DiagramLook): DiagramResult
}
