package com.gabriele.pallino.ui.menu

import com.gabriele.pallino.ui.projects.ProjectIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.spaces.AllSpacesIcon
import com.gabriele.pallino.ui.spaces.SpaceIcon
import com.gabriele.pallino.ui.theme.Header

/**
 * Where an overview is, in its bar: the [space] shown (null for all of them, [spaces]), the [project] picked in the
 * menu if any ([inbox] when it is the space's Inbox), and a word on what is there, not how many ([detail]: "Ranked by
 * importance", "#thesis", "Mon 14 Dec"; empty, nothing).
 */
@Immutable
data class BarPlace(
    val space: Space?,
    val spaces: List<Space>,
    val detail: String,
    val project: String? = null,
    val inbox: Boolean = false,
    /** The key of [project]'s icon, empty for none. */
    val projectIcon: String = "",
)

/**
 * [place] beside ☰: the space's icon and name first, as the menu shows them, then under it the project, with its
 * folder, and [BarPlace.detail]. The page's own name is in the navigation bar already.
 */
@Composable
internal fun BarPlaceTitle(place: BarPlace, h: Header, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (place.space != null) SpaceIcon(place.space, on = true, h, size = 22.dp) else AllSpacesIcon(place.spaces, h, size = 20.dp)
        Column {
            Text(
                place.space?.name ?: "All spaces", color = h.title, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (place.project != null || place.detail.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (place.project != null) {
                    Icon(if (place.inbox) AppIcons.Inbox else ProjectIcons.of(place.projectIcon), null, tint = h.title, modifier = Modifier.size(13.dp))
                }
                Text(
                    buildAnnotatedString {
                        if (place.project != null) {
                            withStyle(SpanStyle(color = h.title, fontWeight = FontWeight.SemiBold)) { append(place.project) }
                            if (place.detail.isNotEmpty()) append(" · ")
                        }
                        append(place.detail)
                    },
                    color = h.fg, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
