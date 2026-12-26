package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A list's dot: full for an item, an outline for a sub-item, at any depth (in a list's panel and in the note's preview). */
@Composable
fun ListDot(level: Int, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(if (level >= 1) 7.dp else 6.dp)
            .then(if (level >= 1) Modifier.border(1.5.dp, color, CircleShape) else Modifier.background(color, CircleShape)),
    )
}
