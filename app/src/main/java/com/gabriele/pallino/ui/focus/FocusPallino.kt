package com.gabriele.pallino.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.focus.Mood
import com.gabriele.pallino.logic.focus.PallinoMood
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.common.LocalCelebrationStage
import com.gabriele.pallino.ui.common.Mascot
import com.gabriele.pallino.ui.common.PallinoMascot
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Header
import java.time.LocalDate

/**
 * Pallino on Focus, in its night square as on the icon: how it feels about the tasks shown, and why, in two lines;
 * under them Review today, with the tasks left for today (none, no button). It hops at a tap and at every task done,
 * and leaves the square while it is out shooting its rockets.
 */
@Composable
internal fun PallinoCard(
    pallino: PallinoMood, h: Header, today: LocalDate, forToday: Int, onReview: () -> Unit, modifier: Modifier = Modifier,
) {
    val stage = LocalCelebrationStage.current
    val tile = if (Appearance.compact) 56.dp else 76.dp
    var taps by remember { mutableIntStateOf(0) }
    val (title, line) = words(pallino, today)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(h.fill)
            .clickable(onClickLabel = "Pat Pallino") { taps++ }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(tile)
                .background(Mascot.Night, RoundedCornerShape(tile * 0.225f))
                .semantics { contentDescription = "Pallino, " + pallino.mood.name.lowercase() },
        ) {
            PallinoMascot(pallino.mood, Modifier.fillMaxSize(), cheers = (stage?.cheers ?: 0) + taps, hidden = { stage?.performing == true })
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = h.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(line, color = h.fg.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 19.sp)
            if (forToday > 0) {
                Spacer(Modifier.height(10.dp))
                ReviewButton(forToday, h, onReview)
            }
        }
    }
}

/** Review today, and how many tasks it goes through: a star, the words and the count in a badge. */
@Composable
private fun ReviewButton(count: Int, h: Header, onReview: () -> Unit) {
    Pill(
        onClick = onReview, background = h.strong, height = 36.dp, startPad = 12.dp, endPad = 6.dp,
    ) {
        Icon(AppIcons.StarFilled, null, tint = h.onStrong, modifier = Modifier.size(16.dp))
        Text("Review today", color = h.onStrong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier.height(24.dp).widthIn(min = 24.dp).background(h.onStrong, CircleShape).padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("$count", color = h.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun words(p: PallinoMood, today: LocalDate): Pair<String, String> = when (p.mood) {
    Mood.Happy -> when {
        !p.justDone -> "All clear" to "Nothing needs you right now."
        p.open == 0 -> "Done, well done!" to "Nothing left to do."
        else -> "Done, well done!" to "${p.open} to go. Keep it up."
    }
    Mood.Calm -> "All calm" to "${p.open} open, nothing pressing."
    Mood.Worried -> p.nearest?.let { t ->
        val day = when (t.deadline?.let { daysFrom(today, it) }) {
            0 -> "today"
            1 -> "tomorrow"
            else -> "in ${t.deadline?.let { daysFrom(today, it) }} days"
        }
        "A deadline is close" to "“${t.title}”, due $day" + (if (t.deadlineTime.isNotEmpty()) ", ${t.deadlineTime}" else "")
    } ?: ((if (p.overdue == 1) "1 task overdue" else "${p.overdue} tasks overdue") to "Better catch up before it piles up.")
    Mood.Sad -> "${p.overdue} tasks overdue" to "Do one and Pallino cheers up."
}
