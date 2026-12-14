package com.gabriele.pallino.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.theme.DisplayFamily
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.HeaderSizes

/**
 * The big title of an overview (Tasks, Notes, Focus, Timeline) on its header [h], in the serif of the titles: the page,
 * as where it is (the space, the project) is in the bar above. Under it the [summary] (the archive's tag); empty, no line.
 */
@Composable
fun OverviewTitle(title: String, h: Header, summary: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title, color = h.title, fontSize = HeaderSizes.title, lineHeight = HeaderSizes.titleLine, fontWeight = FontWeight.SemiBold,
            fontFamily = DisplayFamily, letterSpacing = (-0.8).sp,
        )
        if (summary.isNotEmpty()) Text(summary, color = h.fg, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
