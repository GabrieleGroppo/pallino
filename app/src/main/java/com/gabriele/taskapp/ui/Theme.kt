package com.gabriele.taskapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.gabriele.taskapp.data.Appearance
import com.gabriele.taskapp.data.Ink

/**
 * Material's colours, for what the app takes from it as is (dialogs, menus, text fields, switches). The light
 * theme keeps Material's defaults, as before the dark theme; the dark one takes its surfaces and text from [Ink].
 */
@Composable
fun PallinoTheme(content: @Composable () -> Unit) {
    val colors = if (Appearance.dark) {
        darkColorScheme(
            background = Ink.Surface,
            surface = Ink.Surface,
            surfaceContainerLowest = Ink.Surface,
            surfaceContainerLow = Ink.Elevated,
            surfaceContainer = Ink.Elevated,
            surfaceContainerHigh = Ink.Elevated,
            surfaceContainerHighest = Ink.Chip,
            onBackground = Ink.Text,
            onSurface = Ink.Text,
            onSurfaceVariant = Ink.Muted,
            outline = Ink.Outline,
            outlineVariant = Ink.Line,
            error = Ink.Danger,
        )
    } else {
        MaterialTheme.colorScheme
    }
    MaterialTheme(colorScheme = colors, content = content)
}
