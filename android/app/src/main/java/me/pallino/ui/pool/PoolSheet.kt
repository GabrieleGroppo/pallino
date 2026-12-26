package me.pallino.ui.pool

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.pallino.ui.theme.Ink

/**
 * What comes from the bottom to make tasks, over the pages and the keyboard. It is part of the page and not a window of its
 * own, for the keyboard to stay up as it comes. A tap outside it, called [closes], or Back is [onClose].
 */
@Composable
internal fun PoolSheet(closes: String, onClose: () -> Unit, onTap: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose).semantics { contentDescription = closes })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Ink.Surface)
                // a tap beside its fields isn't one on the page under it
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap).navigationBarsPadding().imePadding(),
            content = content,
        )
    }
}
