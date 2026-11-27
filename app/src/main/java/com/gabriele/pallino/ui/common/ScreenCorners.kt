package com.gabriele.pallino.ui.common

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How round the screen's bottom corners are where the window touches them; 0 where they are square or not known. */
@Immutable
data class ScreenCorners(val bottomStart: Dp, val bottomEnd: Dp)

/**
 * The phone's own rounded corners at the bottom of the window (Android 12 and later say how round they are). Something
 * drawn along the screen's edges follows them, so that its line stays as thick round the corner as along the side.
 */
@Composable
fun screenCorners(): ScreenCorners {
    if (Build.VERSION.SDK_INT < 31) return ScreenCorners(0.dp, 0.dp)
    val insets = LocalView.current.rootWindowInsets ?: return ScreenCorners(0.dp, 0.dp)
    val density = LocalDensity.current
    fun radius(position: Int): Dp = with(density) { (insets.getRoundedCorner(position)?.radius ?: 0).toDp() }
    return ScreenCorners(radius(RoundedCorner.POSITION_BOTTOM_LEFT), radius(RoundedCorner.POSITION_BOTTOM_RIGHT))
}
