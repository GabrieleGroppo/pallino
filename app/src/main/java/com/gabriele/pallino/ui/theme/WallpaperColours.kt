package com.gabriele.pallino.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme

/**
 * Material You: the colours Android draws from the phone's wallpaper, for the light theme and the dark one. With
 * [Appearance.materialYou] on, [Ink] and Material's colours come from here; the spaces keep their own colours.
 */
data class WallpaperColours(val light: ColorScheme, val dark: ColorScheme) {
    companion object {
        /** Whether the phone has wallpaper colours: Android 12 and later. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        /** The wallpaper's colours now, or null before Android 12. */
        fun of(context: Context): WallpaperColours? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                WallpaperColours(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
            } else {
                null
            }
    }
}
