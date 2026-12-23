package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/** The top of a page over the tasks: the way back and its name, with the shape of its [space] when it is about one. */
@Composable
internal fun PageTitle(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, space: Space? = null, tint: Color = Ink.Surface, end: @Composable RowScope.() -> Unit = {}) =
    PageTop(onBack, modifier, space, tint, end = end) {
        Text(
            title, color = Ink.Text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }

/** The same, with what the page has in place of a name that only is read; [back]: what its arrow does, read aloud. */
@Composable
internal fun PageTop(
    onBack: () -> Unit, modifier: Modifier = Modifier, space: Space? = null, tint: Color = Ink.Surface, back: String = "Back",
    end: @Composable RowScope.() -> Unit = {}, title: @Composable () -> Unit,
) = Row(
    Modifier.fillMaxWidth().background(tint).then(modifier).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
) {
    TopButton(AppIcons.Back, back, onBack)
    if (space != null) SpaceMark(space, 26.dp, Modifier.padding(start = 8.dp, end = 4.dp))
    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) { title() }
    end()
}

/**
 * A button at the top of a page, the same on all of them: a filled circle as the user's picture is, larger to touch than
 * to see. [on]: what it does is done (a note is locked), and it stands out; [state] is how that is read aloud.
 */
@Composable
internal fun TopButton(icon: ImageVector, label: String, onClick: () -> Unit, on: Boolean = false, state: String? = null, background: Color = Ink.Chip) = Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label; if (state != null) stateDescription = state },
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(40.dp).background(if (on) Ink.Accent else background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) Ink.OnAccent else Ink.Text, modifier = Modifier.size(20.dp))
    }
}
