package com.gabriele.pallino.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.focus.Mood
import com.gabriele.pallino.logic.focus.PallinoMood
import com.gabriele.pallino.ui.common.LocalCelebrationStage
import com.gabriele.pallino.ui.common.PallinoMascot
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Header

/**
 * Pallino on Focus, as it is, without the icon's square: how it feels about the tasks shown, and why, in a few words
 * beside it, with Review today under them and the tasks left for today (none, no button). It hops at a tap and at
 * every task done, and leaves while it is out shooting its rockets.
 */
@Composable
internal fun PallinoCard(pallino: PallinoMood, h: Header, forToday: Int, onReview: () -> Unit, modifier: Modifier = Modifier) {
    val stage = LocalCelebrationStage.current
    var taps by remember { mutableIntStateOf(0) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "Pat Pallino") { taps++ },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(76.dp).semantics { contentDescription = "Pallino, " + pallino.mood.name.lowercase() }) {
            PallinoMascot(pallino.mood, Modifier.fillMaxSize(), cheers = (stage?.cheers ?: 0) + taps, hidden = { stage?.performing == true })
        }
        Column(Modifier.weight(1f)) {
            Text(words(pallino), color = h.fg, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (forToday > 0) ReviewButton(forToday, h, onReview, Modifier.padding(top = 6.dp))
        }
    }
}

/** Review today, and how many tasks it goes through, in a badge. */
@Composable
private fun ReviewButton(count: Int, h: Header, onReview: () -> Unit, modifier: Modifier = Modifier) {
    Pill(onClick = onReview, background = h.strong, height = 32.dp, startPad = 12.dp, endPad = 5.dp, modifier = modifier) {
        Text("Review today", color = h.onStrong, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier.height(22.dp).widthIn(min = 22.dp).background(h.onStrong, CircleShape).padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("$count", color = h.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Why Pallino feels as it does, in a few words: the tasks themselves are in the list under it. */
private fun words(p: PallinoMood): String = when (p.mood) {
    Mood.Happy -> if (p.justDone) "Done, well done!" else "All clear"
    Mood.Calm -> "All calm"
    Mood.Worried -> if (p.nearest != null) "A deadline is close" else if (p.overdue == 1) "1 task overdue" else "${p.overdue} tasks overdue"
    Mood.Sad -> if (p.overdue == 1) "1 task overdue" else "${p.overdue} tasks overdue"
}
