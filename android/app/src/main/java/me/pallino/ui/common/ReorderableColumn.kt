package me.pallino.ui.common

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/**
 * Rows the user puts in order, one for each of [ids]: a [row] is dragged by what has its `handle` ([DragHandle]), and has
 * the Move up and Move down actions of a screen reader on its `modifier`. Let go, [onMove] says from where to where.
 */
@Composable
fun <K : Any> ReorderableColumn(
    ids: List<K>, onMove: (from: Int, to: Int) -> Unit, modifier: Modifier = Modifier, gap: Dp = 0.dp,
    row: @Composable (id: K, modifier: Modifier, handle: Modifier) -> Unit,
) {
    // the order shown: the rows' own, or while one is dragged, where it has got to. One state for as long as the column
    // is there, since the handles' gestures outlive a change of the rows
    var order by remember { mutableStateOf(ids) }
    var dragged by remember { mutableStateOf<K?>(null) }
    var from by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<K, Int>() }
    val between = with(LocalDensity.current) { gap.toPx() }
    val current by rememberUpdatedState(ids)
    val move by rememberUpdatedState(onMove)
    LaunchedEffect(ids) {
        order = ids
        dragged = null
        offset = 0f
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        order.forEachIndexed { i, id ->
            val lifted = dragged == id
            // the row moves with its place, and the finger stays on its handle: let go, it would pull the page down
            key(id) {
                row(
                    id,
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f }
                        .then(if (lifted) Modifier.shadow(8.dp, RoundedCornerShape(12.dp)) else Modifier)
                        .onSizeChanged { heights[id] = it.height }
                        .semantics {
                            customActions = buildList {
                                if (i > 0) add(CustomAccessibilityAction("Move up") { move(i, i - 1); true })
                                if (i < order.lastIndex) add(CustomAccessibilityAction("Move down") { move(i, i + 1); true })
                            }
                        },
                    Modifier.pointerInput(id) {
                        detectDragGestures(
                            onDragStart = {
                                dragged = id
                                from = order.indexOf(id)
                                offset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                if (dragged != id) return@detectDragGestures
                                offset += amount.y
                                val at = order.indexOf(id)
                                // past half of the row below or above, the two change places
                                val below = order.getOrNull(at + 1)?.let { heights[it] }
                                val above = order.getOrNull(at - 1)?.let { heights[it] }
                                if (below != null && offset > below / 2f) {
                                    order = order.toMutableList().apply { add(at + 1, removeAt(at)) }
                                    offset -= below + between
                                } else if (above != null && offset < -above / 2f) {
                                    order = order.toMutableList().apply { add(at - 1, removeAt(at)) }
                                    offset += above + between
                                }
                            },
                            onDragEnd = {
                                val to = order.indexOf(id)
                                if (dragged == id && from >= 0 && to >= 0 && to != from) move(from, to)
                                dragged = null
                                offset = 0f
                            },
                            onDragCancel = {
                                order = current
                                dragged = null
                                offset = 0f
                            },
                        )
                    },
                )
            }
        }
    }
}

/** This list with the one at [from] moved to [to]; as it is when either isn't there. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

/** What a row of a [ReorderableColumn] is dragged by: [handle] is the one the column gives it. */
@Composable
fun DragHandle(name: String, handle: Modifier) {
    Box(
        handle
            .size(width = 44.dp, height = 56.dp)
            .semantics { contentDescription = "Drag $name to move it" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Grip, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
    }
}
