package me.pallino.ui.pool

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.pallino.ui.theme.Ink

/**
 * What comes from the bottom to make tasks, over the pages and the keyboard. It is part of the page and not a window of its
 * own, for the keyboard to stay up as it comes. However tall, what is under it shows at the top. A tap outside it, called
 * [closes], or Back is [onClose]; with no [closes] a tap outside does nothing, for what would be lost.
 */
@Composable
internal fun PoolSheet(closes: String?, onClose: () -> Unit, onTap: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val tapped by rememberUpdatedState(onTap)
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).then(if (closes != null) Modifier.semantics { contentDescription = closes } else Modifier.clearAndSetSemantics {})
                .clickable(remember { MutableInteractionSource() }, indication = null) { if (closes != null) onClose() },
        )
        Column(
            Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 24.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Ink.Surface)
                // a tap beside its fields isn't one on the page under it; not clickable, or all in it is read aloud as one button
                .pointerInput(Unit) { detectTapGestures { tapped() } }.navigationBarsPadding().imePadding(),
            content = content,
        )
    }
}
