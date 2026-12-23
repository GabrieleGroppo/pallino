package me.pallino.ui.focus

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.TaskId
import me.pallino.logic.cannotWait
import me.pallino.logic.firstDay
import me.pallino.logic.projectSlug
import me.pallino.ui.AppIcons
import me.pallino.ui.RoundIconButton
import me.pallino.ui.pool.PoolRow
import me.pallino.ui.pool.whenOf
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk

/** With nothing urgent, how many of the next ones are shown. */
private const val NEXT_ONES = 3

/**
 * Focus as a mode one goes into from the tasks: what can't wait, the most important first, with Pallino and the review of
 * today; everything else is out of sight until [onExit]. With nothing urgent, the few that come next.
 */
@Composable
internal fun FocusMode(state: FocusUiState, onAction: (FocusAction) -> Unit, onReview: () -> Unit, onOpenTask: (TaskId) -> Unit, onExit: () -> Unit) {
    val urgent = remember(state.ranked, state.tasks, state.today) { state.ranked.cannotWait(state.tasks, state.today) }
    val titles = remember(state.tasks) { state.tasks.associate { it.id to it.title } }
    val shown = urgent.ifEmpty { state.ranked.take(NEXT_ONES) }
    val waiting = state.ranked.size - shown.size
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    Column(Modifier.fillMaxSize().background(Ink.NeutralContainer).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PallinoCard(state.pallino, WorkspaceInk.header, forToday = state.todayQueue.size, onReview = onReview, Modifier.weight(1f))
            RoundIconButton(AppIcons.Close, "Leave Focus", onExit, size = 48.dp, iconSize = 22.dp, background = Ink.Surface, tint = Ink.Text)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item("said") {
                Text(
                    if (shown.isEmpty()) "All done. Nothing needs you right now." else if (urgent.isEmpty()) "Nothing is urgent. Next up:" else "Only what can’t wait",
                    color = Ink.Text, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp).semantics { heading() },
                )
            }
            // the rows of the list of tasks, in the order of what matters most; a subtask says what it is part of
            items(shown, key = { it.task.id.value }) { (t) ->
                val parent = t.parentId?.let(titles::get)?.let { "Part of “$it”" }
                PoolRow(
                    t, state.spaceOf(t.space), time = listOfNotNull(parent, whenOf(t, state.today, hours24).ifEmpty { null }).joinToString(" · "),
                    name = t.projectId?.let(state.projectNames::get)?.let(::projectSlug), progress = null,
                    onToggle = { onAction(FocusAction.Toggled(t.id)) }, onOpen = { onOpenTask(t.id) }, late = t.firstDay()?.isBefore(state.today) == true,
                )
            }
            if (waiting > 0) item("waiting") {
                Text(if (waiting == 1) "One more can wait." else "$waiting more can wait.", color = Ink.Muted, fontSize = 15.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp))
            }
        }
    }
}
