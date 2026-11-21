package com.gabriele.pallino.ui.sharing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.sharing.QrCode

/**
 * [text] as a QR code, square, with the quiet zone of four modules readers need. Always black on white, in either
 * theme: a reader looks for dark modules on a light ground.
 */
@Composable
fun QrImage(text: String, description: String, modifier: Modifier = Modifier) {
    val qr = remember(text) { QrCode.of(text) }
    Canvas(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .semantics { contentDescription = description },
    ) {
        val quiet = 4
        val module = size.minDimension / (qr.size + 2 * quiet)
        // a hair over a module, so that no line of the ground shows between neighbours
        val cell = Size(module + 0.5f, module + 0.5f)
        for (y in 0 until qr.size) for (x in 0 until qr.size) {
            if (qr[x, y]) drawRect(Color.Black, Offset((x + quiet) * module, (y + quiet) * module), cell)
        }
    }
}
