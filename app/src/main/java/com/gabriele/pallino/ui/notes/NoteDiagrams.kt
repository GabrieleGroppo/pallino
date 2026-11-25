package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.gabriele.pallino.data.diagrams.DiagramLook
import com.gabriele.pallino.data.diagrams.DiagramRenderer
import com.gabriele.pallino.data.diagrams.DiagramResult
import com.gabriele.pallino.logic.notes.diagramFits
import com.gabriele.pallino.logic.notes.diagramKind
import com.gabriele.pallino.ui.theme.Header

/**
 * What draws the notes' diagrams (```mermaid), provided at the root from the app's container. Null in a screen on its
 * own (a test): a diagram then shows as its code.
 */
val LocalDiagrams = staticCompositionLocalOf<DiagramRenderer?> { null }

/** A diagram on a page of [this] header: its text and lines, its shapes in the fill of chips, on its background. */
internal fun Header.diagramLook() = DiagramLook(ink = fg.toArgb(), fill = fill.compositeOver(bg).toArgb(), paper = bg.toArgb(), accent = accent.toArgb())

/** A diagram on a card of [cardBg], written in [onCard]. */
internal fun cardDiagramLook(cardBg: Color, onCard: Color, accent: Color) = DiagramLook(
    ink = onCard.toArgb(), fill = onCard.copy(alpha = 0.1f).compositeOver(cardBg).toArgb(), paper = cardBg.toArgb(), accent = accent.toArgb(),
)

/**
 * [source] drawn in [look]: what is known of it at once, then what the drawing gives. Null while it is drawn, and where
 * nothing draws diagrams or the text is too long for one. A text that changes keeps the diagram before until the new one
 * is drawn, so nothing jumps.
 */
@Composable
private fun rememberDiagram(source: String, look: DiagramLook): DiagramResult? {
    val renderer = LocalDiagrams.current
    if (renderer == null || !diagramFits(source)) return null
    val known = remember(renderer, source, look) { renderer.known(source, look) }
    val drawn by produceState(known, renderer, source, look) {
        value = renderer.known(source, look) ?: renderer.draw(source, look)
    }
    return drawn
}

/**
 * A diagram of a note's preview, in the middle of the page, at its own size or narrower to fit; a tap opens it on the
 * whole screen, to zoom in. While it is drawn, or when it can't be, its code shows as it is written, with what went
 * wrong under it.
 */
@Composable
internal fun DiagramBlock(source: String, h: Header) {
    val look = remember(h) { h.diagramLook() }
    when (val d = rememberDiagram(source, look)) {
        is DiagramResult.Drawn -> DiagramPicture(d, source, h.bg)
        is DiagramResult.Failed -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CodeBlock(source, h)
            Text(d.reason, color = h.fg.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }
        null -> CodeBlock(source, h)
    }
}

@Composable
private fun DiagramPicture(d: DiagramResult.Drawn, source: String, background: Color) {
    var open by remember(d) { mutableStateOf(false) }
    val what = remember(source) { "Diagram: " + diagramKind(source) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = d.file,
            contentDescription = what,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(minOf(d.width.dp, maxWidth))
                .aspectRatio(d.width.toFloat() / d.height)
                .clickable(role = Role.Image, onClickLabel = "Open the diagram") { open = true },
        )
    }
    if (open) PictureViewer(d.file, "", background) { open = false }
}

/** A diagram on a card: drawn small, cut to a band like a picture; else [orCode], its first lines. */
@Composable
internal fun CardDiagram(source: String, look: DiagramLook, orCode: @Composable () -> Unit) {
    val d = rememberDiagram(source, look)
    if (d !is DiagramResult.Drawn) {
        orCode()
        return
    }
    AsyncImage(
        model = d.file,
        contentDescription = "Diagram: " + diagramKind(source),
        contentScale = ContentScale.Fit,
        alignment = Alignment.CenterStart,
        modifier = Modifier.widthIn(max = d.width.dp).heightIn(max = 140.dp).aspectRatio(d.width.toFloat() / d.height),
    )
}
