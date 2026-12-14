package com.gabriele.pallino.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.DisplayFamily
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.HeaderSizes

/**
 * The big title of an overview (Tasks, Notes, Focus, Timeline) on its header [h], in the serif of the titles, with [place] under it (the space
 * shown, on Focus and Timeline) and the [summary] ("7 open · University"), after [summaryIcon] if any. Small
 * ([Appearance.compact]) the title is smaller and the place and the summary share one line under it.
 */
@Composable
fun OverviewTitle(
    title: String, h: Header, summary: String, modifier: Modifier = Modifier, place: String? = null, summaryIcon: ImageVector? = null,
) {
    val small = Appearance.compact
    Column(modifier) {
        Text(
            title, color = h.title, fontSize = HeaderSizes.title, lineHeight = HeaderSizes.titleLine, fontWeight = FontWeight.SemiBold,
            fontFamily = DisplayFamily, letterSpacing = (if (small) -0.3 else -0.8).sp,
        )
        if (place != null && !small) Text(place, color = h.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = if (small) 1.dp else 2.dp),
        ) {
            if (summaryIcon != null) Icon(summaryIcon, null, tint = h.fg, modifier = Modifier.size(if (small) 13.dp else 14.dp))
            if (place != null && small) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = h.title, fontWeight = FontWeight.Medium)) { append(place) }
                        append(" · $summary")
                    },
                    color = h.fg, fontSize = 13.sp, lineHeight = 17.sp,
                )
            } else {
                Text(summary, color = h.fg, fontSize = if (small) 13.sp else 14.sp, lineHeight = if (small) 17.sp else TextUnit.Unspecified)
            }
        }
    }
}
