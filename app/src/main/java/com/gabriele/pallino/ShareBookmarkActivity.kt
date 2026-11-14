package com.gabriele.pallino

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.data.bookmarks.SharedBookmark
import com.gabriele.pallino.logic.bookmarks.sharedBookmark
import com.gabriele.pallino.ui.bookmarks.ShareBookmarkScreen
import com.gabriele.pallino.ui.bookmarks.ShareBookmarkViewModel
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.PallinoTheme
import com.gabriele.pallino.ui.theme.WallpaperColours

/** A short, independent share flow. Finishing returns to the sending app, preserving MainActivity's draft. */
class ShareBookmarkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initial = sharedBookmarkIn(intent)
        if (initial == null) {
            finish()
            return
        }
        val container = (application as PallinoApp).container
        Appearance.systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        Appearance.wallpaper = WallpaperColours.of(this)
        setContent {
            val model: ShareBookmarkViewModel = viewModel(factory = ShareBookmarkViewModel.factory(container, initial))
            val state by model.uiState.collectAsStateWithLifecycle()
            if (!state.isLoading) {
                Appearance.theme = state.theme
                Appearance.lowColour = state.lowColour
                Appearance.materialYou = state.materialYou
            }
            // the page is in the space's colour, as Add's header: dark icons only on the light grey of low colour
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !Appearance.dark && Appearance.lowColour
                    isAppearanceLightNavigationBars = !Appearance.dark && Appearance.lowColour
                }
            }
            LaunchedEffect(state.savedIn) {
                state.savedIn?.let { space ->
                    Toast.makeText(this@ShareBookmarkActivity, "Bookmark saved to $space", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            PallinoTheme { ShareBookmarkScreen(state, model::onAction, ::finish) }
        }
    }
}

/** Only text shares are handled: no files or URI permissions are needed to save a public web link. */
internal fun sharedBookmarkIn(intent: Intent?): SharedBookmark? {
    if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
    val title = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()
        ?: intent.getCharSequenceExtra(Intent.EXTRA_TITLE)?.toString().orEmpty()
    return sharedBookmark(text, title)
}
