package me.pallino.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.MIN_PICTURE_WIDTH
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.pictureWidth
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Header
import kotlin.math.abs
import kotlin.math.roundToInt

/** The picture selected in a note being written, by the place of the text its line starts at; null: none. */
@Stable
internal class PictureSelection {
    var at by mutableStateOf<Int?>(null)
}

private val GripWidth = 6.dp
private val GripHeight = 28.dp

/** How far from a side of the picture, in and out, a finger takes its handle; and up and down from its middle. */
private val GripReach = 24.dp
private val GripReachDown = 32.dp

/** How much a tap on − or + changes a picture's width, in percent. */
private const val WIDTH_STEP = 5

/** The handle of the picture at [picture] that [position] is on: -1 the left one, 1 the right one, 0 none. */
internal fun pictureHandleAt(picture: Rect, position: Offset, density: Density): Int = with(density) {
    if (abs(position.y - picture.center.y) > GripReachDown.toPx()) return 0
    val left = abs(position.x - picture.left)
    val right = abs(position.x - picture.right)
    when {
        minOf(left, right) > GripReach.toPx() -> 0
        right <= left -> 1
        else -> -1
    }
}

/**
 * A handle dragged from [down], on the [side] of a picture [from] percent of a [page] wide: [onWidth] at each move, then
 * null as the finger goes. The width it is left at; null when the drag was taken away. The picture stays in the middle,
 * so both its sides move as much as the finger.
 */
internal suspend fun AwaitPointerEventScope.dragPictureWidth(
    down: PointerInputChange, side: Int, page: Float, from: Int, onWidth: (Int?) -> Unit,
): Int? {
    var width = from
    try {
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return null
            if (c.isConsumed) return null
            c.consume()
            if (!c.pressed) return width
            val next = pictureWidth((from + side * 200f * (c.position.x - down.position.x) / page).roundToInt())
            if (next != width) {
                width = next
                onWidth(width)
            }
        }
    } finally {
        onWidth(null)
    }
}

/**
 * What the picture selected has around it, at [picture] of the text: its edge, a handle on each side, how wide it is
 * while [dragging]. They take no taps: the text's field does ([pictureHandleAt]). TalkBack changes the width as a
 * slider's ([onWidth]).
 */
@Composable
internal fun PictureHandles(picture: Rect, width: Int, dragging: Boolean, h: Header, onWidth: (Int) -> Unit) {
    val density = LocalDensity.current
    with(density) {
        val shape = RoundedCornerShape(PictureCorner)
        Box(
            Modifier
                .offset { IntOffset(picture.left.roundToInt(), picture.top.roundToInt()) }
                .size(picture.width.toDp(), picture.height.toDp())
                .border(2.dp, h.accent, shape)
                .semantics {
                    contentDescription = "Picture width"
                    stateDescription = "$width%"
                    progressBarRangeInfo = ProgressBarRangeInfo(width.toFloat(), MIN_PICTURE_WIDTH.toFloat()..100f)
                    setProgress { onWidth(pictureWidth(it.roundToInt())); true }
                },
        ) {
            listOf(Alignment.CenterStart to -1, Alignment.CenterEnd to 1).forEach { (side, out) ->
                Box(
                    Modifier
                        .align(side)
                        .offset(x = GripWidth / 2 * out)
                        .size(GripWidth, GripHeight)
                        .background(Color.White, CircleShape)
                        .border(1.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
                )
            }
            if (dragging) Text(
                "$width%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * The bar of the picture selected in [text], in the place of the formatting one: narrower and wider with its width
 * between, the whole page, its caption ([onCaption]; null where there is no editor for it), itself on the whole screen,
 * and Delete. Nothing when none is selected. Back leaves the picture.
 */
@Composable
internal fun PictureBar(
    text: String, selection: PictureSelection, h: Header, onWidth: (Int, Int) -> Unit, onDelete: (Int) -> Unit, modifier: Modifier = Modifier,
    onCaption: ((Int) -> Unit)? = null,
) {
    val at = selection.at ?: return
    val picture = remember(text, at) { pictureLineAt(text, at) } ?: return
    val files = LocalPictureFiles.current
    var whole by remember(at) { mutableStateOf(false) }
    BackHandler { selection.at = null }
    EditorBar(h, "Picture", modifier) {
        Group {
            BarButton(AppIcons.Minus, "Narrower", h, enabled = picture.width > MIN_PICTURE_WIDTH) { onWidth(at, pictureWidth(picture.width - WIDTH_STEP)) }
            Text("${picture.width}%", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
            BarButton(AppIcons.Plus, "Wider", h, enabled = picture.width < 100) { onWidth(at, pictureWidth(picture.width + WIDTH_STEP)) }
            BarButton(AppIcons.FullWidth, "Full width", h, enabled = picture.width < 100) { onWidth(at, 100) }
        }
        Group {
            if (onCaption != null) BarButton(AppIcons.Edit, "Caption", h) { onCaption(at) }
            if (files != null) BarButton(AppIcons.Expand, "Open the picture", h) { whole = true }
            BarButton(AppIcons.Trash, "Delete the picture", h) {
                selection.at = null
                onDelete(at)
            }
        }
    }
    if (whole && files != null) PictureViewer(files.full(pictureName(picture.path)), picture.caption) { whole = false }
}
