package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import me.pallino.data.attachments.Picture
import me.pallino.logic.notes.MIN_PICTURE_WIDTH
import me.pallino.logic.notes.imageLineRe
import me.pallino.logic.notes.pictureWidth
import me.pallino.logic.notes.unescapeCaption
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Header
import kotlin.math.roundToInt

/**
 * A picture where the note is written, its line [source]: a tap selects it ([selected]), as one thing with the text
 * around it. Then it has a frame, a grip in its corner that makes it wider or narrower ([onResize], in percent of the
 * page; tapped twice, as wide as the page again) and a button that opens it whole.
 */
@Composable
internal fun LivePicture(source: String, picture: Picture?, h: Header, selected: Boolean, onSelect: () -> Unit, onResize: (Int) -> Unit) {
    val m = remember(source) { imageLineRe.matchEntire(source) } ?: return
    val width = remember(source) { m.groupValues[3].toIntOrNull()?.let(::pictureWidth) ?: 100 }
    // while the grip is dragged: the text changes once, as it is let go
    var dragged by remember(source) { mutableStateOf<Int?>(null) }
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val page = constraints.maxWidth.coerceAtLeast(1)
        val resize by rememberUpdatedState(onResize)
        NotePicture(m.groupValues[2], unescapeCaption(m.groupValues[1]), picture, h.fg, dragged ?: width, onTap = onSelect) { open ->
            if (!selected) return@NotePicture
            Box(Modifier.matchParentSize().border(3.dp, h.accent, RoundedCornerShape(12.dp)))
            Box(
                Modifier
                    .align(Alignment.TopEnd).padding(8.dp).size(36.dp).background(h.strong, CircleShape)
                    .clickable(role = Role.Button, onClick = open)
                    .semantics { contentDescription = "Open the picture" },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Eye, null, tint = h.onStrong, modifier = Modifier.size(18.dp)) }
            Box(
                Modifier
                    .align(Alignment.BottomEnd).padding(8.dp).size(36.dp).background(h.strong, CircleShape)
                    .pointerInput(source) { detectTapGestures(onDoubleTap = { if (width != 100) resize(100) }) }
                    .pointerInput(source, page) {
                        var at = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { at = width.toFloat() },
                            onDragEnd = { dragged?.let { if (it != width) resize(it) } },
                            onDragCancel = { dragged = null },
                        ) { change, by ->
                            change.consume()
                            // in the middle of the page: its two sides move together
                            at += 2f * by / page * 100f
                            dragged = pictureWidth(at.roundToInt())
                        }
                    }
                    .semantics {
                        contentDescription = "Width of the picture"
                        progressBarRangeInfo = ProgressBarRangeInfo((dragged ?: width).toFloat(), MIN_PICTURE_WIDTH.toFloat()..100f)
                        setProgress { to -> resize(pictureWidth(to.roundToInt())); true }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.UpDown, null, tint = h.onStrong, modifier = Modifier.size(18.dp).rotate(90f)) }
        }
    }
}
