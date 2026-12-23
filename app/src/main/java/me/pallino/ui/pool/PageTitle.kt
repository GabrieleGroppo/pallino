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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/** The top of a page over the tasks: the way back and its name, with the shape of its [space] when it is about one. */
@Composable
internal fun PageTitle(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, space: Space? = null, tint: Color = Ink.Surface, end: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().background(tint).then(modifier).padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
        Icon(AppIcons.Back, null, tint = Ink.Text, modifier = Modifier.size(22.dp))
    }
    if (space != null) SpaceMark(space, 26.dp, Modifier.padding(start = 2.dp, end = 8.dp))
    Text(
        title, color = Ink.Text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
    )
    end()
}
