package me.pallino.ui.pool

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.theme.Ink
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A stretch of the list the rail goes through: its [label], where it starts and how many rows it has. */
internal data class RailStop(val label: String, val first: Int, val rows: Int)

/** How much of the rail each stop gets: the more tasks the more, but a long one doesn't squeeze the others. */
internal fun railShares(stops: List<RailStop>): List<Float> {
    val w = stops.map { 1f + sqrt(it.rows.toFloat()) }
    val all = w.sum()
    return w.map { it / all }
}

/** The row at [part] (0 to 1) of the rail. */
internal fun rowAt(stops: List<RailStop>, part: Float): Pair<RailStop, Int> {
    val shares = railShares(stops)
    var left = part.coerceIn(0f, 1f)
    stops.forEachIndexed { i, s ->
        if (left <= shares[i] || i == stops.lastIndex) return s to s.first + ((left / shares[i]).coerceIn(0f, 1f) * (s.rows - 1).coerceAtLeast(0)).roundToInt()
        left -= shares[i]
    }
    error("no stops")
}

/** Where [row] is on the rail, 0 to 1. */
internal fun partOf(stops: List<RailStop>, row: Int): Float {
    val shares = railShares(stops)
    val i = stops.indexOfLast { it.first <= row }
    if (i < 0) return 0f
    return shares.take(i).sum() + shares[i] * ((row - stops[i].first).toFloat() / stops[i].rows.coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** The rail is there for lists longer than this many screens. */
private const val LONG = 2.5f

/**
 * A long list by date, at the right edge: dragged, it goes from today to months from now, saying where one is. Only a
 * quicker way for the finger: with a screen reader the headers are what one goes through.
 */
@Composable
internal fun PoolRail(list: LazyListState, stops: List<RailStop>, modifier: Modifier = Modifier) {
    val long by remember(list) { derivedStateOf { list.layoutInfo.let { it.visibleItemsInfo.isNotEmpty() && it.totalItemsCount > it.visibleItemsInfo.size * LONG } } }
    if (!long || stops.size < 2) return
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val now by rememberUpdatedState(stops)
    var dragged by remember { mutableStateOf<RailStop?>(null) }
    var finger by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(modifier.fillMaxHeight().padding(vertical = 12.dp).clearAndSetSemantics {}) {
        val height = constraints.maxHeight.toFloat()
        val at by remember(list, stops) { derivedStateOf { partOf(stops, list.firstVisibleItemIndex) } }
        val y = if (dragged != null) finger else at * height
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(26.dp).systemGestureExclusion().pointerInput(Unit) {
                fun go(to: Float) {
                    finger = to.coerceIn(0f, size.height.toFloat())
                    val (stop, row) = rowAt(now, finger / size.height)
                    if (dragged != null && dragged != stop) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    dragged = stop
                    scope.launch { list.scrollToItem(row) }
                }
                detectVerticalDragGestures(onDragStart = { go(it.y) }, onDragEnd = { dragged = null }, onDragCancel = { dragged = null }) { change, _ -> change.consume(); go(change.position.y) }
            },
        ) {
            // where each stretch of time starts
            var from = 0f
            railShares(stops).forEach { share ->
                val top = from * height
                Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(-8.dp.roundToPx(), top.roundToInt()) }.size(width = 7.dp, height = 2.dp).background(Ink.Handle, CircleShape))
                from += share
            }
            Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(-6.dp.roundToPx(), (y - 14.dp.toPx()).roundToInt().coerceAtLeast(0)) }.size(width = 5.dp, height = 28.dp).background(if (dragged != null) Ink.Text else Ink.Outline, CircleShape))
        }
        AnimatedVisibility(dragged != null, Modifier.align(Alignment.TopEnd).offset { IntOffset(-34.dp.roundToPx(), (y - 20.dp.toPx()).roundToInt().coerceAtLeast(0)) }, enter = fadeIn(), exit = fadeOut()) {
            var last by remember { mutableStateOf("") }
            dragged?.let { last = it.label }
            Text(last, color = Ink.OnAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Ink.Accent, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 9.dp))
        }
    }
}
