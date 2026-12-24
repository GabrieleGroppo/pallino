package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.NavBarHeight
import me.pallino.ui.theme.Ink

/**
 * Goes to the pool with its line ready to write, from any other page: where it is there, the pages show the line in place
 * of the navigation bar, so there is one thing at the bottom everywhere. Null on a screen on its own, which keeps the bar.
 */
val LocalPoolLine = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Whether the pages speak of notes and tags: not where the pool is, which is tasks and projects only. What there is of them stays as it is. */
internal val notesAndTags: Boolean @Composable @ReadOnlyComposable get() = LocalPoolLine.current == null

/** The pool's line as the other pages show it, as tall as the navigation bar it takes the place of. */
@Composable
internal fun PoolLineButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.background(Ink.Surface).navigationBarsPadding().height(NavBarHeight), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(50.dp).clip(CircleShape).background(Ink.Elevated).border(1.5.dp, Ink.Outline, CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Go to your tasks", onClick = onClick).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
            Text("Write a task, or find anything", color = Ink.Muted, fontSize = 17.sp, maxLines = 1)
        }
    }
}
