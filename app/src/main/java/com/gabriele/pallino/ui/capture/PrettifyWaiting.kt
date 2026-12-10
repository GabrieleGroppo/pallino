package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.notes.PallinoThinking
import com.gabriele.pallino.ui.theme.Header

/** While AI tidies the task: Pallino thinking, where it is done, and Cancel (the task stays as written). */
@Composable
internal fun PrettifyWaiting(h: Header, inCloud: Boolean, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(h.fill).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PallinoThinking(h.fg, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Text("Prettifying…", color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(if (inCloud) "In the cloud, with your key" else "On this phone", color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp)
        }
        Pill(onClick = onCancel, background = h.fill, height = 36.dp, startPad = 12.dp, endPad = 12.dp) {
            Text("Cancel", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
