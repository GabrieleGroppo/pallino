package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.ai.AiExtraction
import me.pallino.logic.pool.SpokenTask
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.theme.Ink
import java.time.LocalDate

/**
 * Speaking tasks, on the whole screen: what is heard as it is said, then the tasks found in it, to look at before they are
 * added. One left out is not added, and more can be said after them. Nothing is saved until the arrow.
 */
@Composable
internal fun SpokenPage(voice: PoolVoice, spoken: Spoken?, onAction: (PoolAction) -> Unit) {
    val today = LocalToday.current
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val tasks = spoken?.tasks.orEmpty()
    val busy = voice.on || spoken?.reading == true
    val close = { voice.cancel(); onAction(PoolAction.SpokenClosed) }
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(Ink.Surface).clickable(remember { MutableInteractionSource() }, indication = null) {}.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when { voice.phase == PoolVoice.Phase.Listening -> "Listening"; busy -> if (spoken?.inCloud == true) "Asking the AI…" else "Finding the tasks…"; tasks.isEmpty() -> "No task in there"; tasks.size == 1 -> "1 task"; else -> "${tasks.size} tasks" },
                color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            )
            LineButton(AppIcons.Close, "Close what was said", filled = false, onClick = close)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            if (busy) Text(
                if (voice.on) voice.heard.ifEmpty { if (tasks.isEmpty()) "Say all you have to do" else "What else?" } else spoken?.said.orEmpty(),
                color = if (voice.on && voice.heard.isNotEmpty()) Ink.Text else Ink.Muted, fontSize = 26.sp, lineHeight = 36.sp,
                modifier = Modifier.padding(end = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            ) else if (spoken != null) {
                if (tasks.isEmpty()) Text("“${spoken.said}”", color = Ink.Muted, fontSize = 18.sp, modifier = Modifier.padding(end = 12.dp))
                tasks.forEachIndexed { i, t -> SpokenRow(t, today, hours24) { onAction(PoolAction.SpokenDropped(i)) } }
                howRead(spoken)?.let { Text(it, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, end = 12.dp)) }
            }
        }
        if (busy) {
            VoiceDots(Ink.Accent, if (voice.phase == PoolVoice.Phase.Listening) voice.loud else 0f, Modifier.padding(horizontal = 40.dp).fillMaxWidth().height(200.dp))
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                if (voice.phase == PoolVoice.Phase.Listening) Chip("Done", voice::toggle, background = Ink.Accent, ink = Ink.OnAccent, said = "Done speaking") { Icon(AppIcons.Check, null, tint = Ink.OnAccent, modifier = Modifier.size(18.dp)) }
            }
        } else Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Chip("Say more", voice::toggle) { VoiceDots(Ink.Text, Modifier.size(20.dp)) }
            if (tasks.isNotEmpty()) LineButton(AppIcons.ArrowUp, if (tasks.size == 1) "Add the task" else "Add ${tasks.size} tasks", filled = true) { onAction(PoolAction.SpokenAdded) }
        }
    }
}

@Composable
private fun SpokenRow(t: SpokenTask, today: LocalDate, hours24: Boolean, onDrop: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = if (t.parent != null) 20.dp else 0.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(t.task.title, color = Ink.Text, fontSize = 17.sp)
            val more = detailsOf(t, today, hours24)
            if (more.isNotEmpty()) Text(more, color = Ink.Muted, fontSize = 14.sp)
        }
        LineButton(AppIcons.Close, "Leave out ${t.task.title}", filled = false, onClick = onDrop)
    }
}

/** "Tomorrow 18:00 · by Friday · !! · #thesis · @Luca". */
private fun detailsOf(spoken: SpokenTask, today: LocalDate, hours24: Boolean): String = spoken.task.let { t ->
    listOfNotNull(
        whenOf(t.copy(deadline = null), today, hours24).ifEmpty { null },
        t.deadline?.let { whenOf(t.copy(day = null), today, hours24) },
        t.recurrence?.label, "!".repeat(4 - t.prio).ifEmpty { null },
        spoken.name?.let { "#$it" }, t.who.takeIf { it.isNotEmpty() && it != ME }?.let { "@$it" }, t.location.ifEmpty { null },
    ).joinToString(" · ")
}

/** Why the AI didn't read it, if it didn't. */
private fun howRead(spoken: Spoken): String? = when (spoken.problem) {
    null -> if (spoken.byAi) null else "Read without AI, one task per sentence. You can turn it on in Profile → AI."
    AiExtraction.ModelMissing -> "Read without AI: its model is not downloaded. Get it in Profile → AI."
    AiExtraction.KeyMissing, AiExtraction.KeyRejected -> "Read without AI: check your key in Profile → AI."
    AiExtraction.NoCredit, AiExtraction.RateLimited -> "Read without AI: your key has no requests left for now."
    AiExtraction.Offline -> "Read without AI: it can't be reached now."
    else -> "Read without AI: it couldn't read this."
}
