package me.pallino.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.TaskId
import me.pallino.logic.focus.Mood
import me.pallino.logic.pool.PoolLine
import me.pallino.logic.pool.PoolTarget
import me.pallino.logic.timeOf
import me.pallino.ui.LocalClock
import me.pallino.ui.Pill
import me.pallino.ui.common.EmptyDesert
import me.pallino.ui.common.PallinoMascot
import me.pallino.ui.pool.NewTaskFields
import me.pallino.ui.pool.PoolLineBar
import me.pallino.ui.pool.PoolReading
import me.pallino.ui.pool.SpaceSwitch
import me.pallino.ui.pool.PoolAction
import me.pallino.ui.pool.PoolUiState
import me.pallino.ui.pool.written
import me.pallino.ui.theme.DisplayFamily
import me.pallino.ui.theme.Ink
import java.time.LocalDateTime

private const val STEPS = 5
private const val EXAMPLE = "Call Luca tomorrow at 18 ~15m"

private enum class Stage { Hello, Line, Sheet, Pages }

/**
 * A rehearsal with the app's own controls. The practice data only lives here, independent of
 * the user's drafts, the repositories and the reminders.
 */
@Composable
internal fun QuickTour(onExit: () -> Unit) {
    var stage by rememberSaveable { mutableStateOf(Stage.Hello) }
    var line by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(written(EXAMPLE)) }
    val clock = LocalClock.current
    val now = rememberSaveable { LocalDateTime.now(clock) }
    val personal = remember { Space("Personal", 0, id = SpaceId("tour-personal")) }
    val read = remember(line.text, now) { PoolLine(line.text, now) }
    val task = remember(read) { read.task(personal.id).copy(id = TaskId("tour-call")) }
    val focus = LocalFocusManager.current
    fun leave() {
        focus.clearFocus()
        onExit()
    }
    BackHandler {
        when (stage) {
            Stage.Hello -> leave()
            Stage.Line -> stage = Stage.Hello
            Stage.Sheet -> stage = Stage.Line
            Stage.Pages -> stage = Stage.Sheet
        }
    }
    Column(Modifier.fillMaxSize().background(Ink.Surface).safeDrawingPadding()) {
        when (stage) {
            Stage.Hello -> {
                TourBar(0, ::leave)
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyDesert(Modifier.widthIn(max = 340.dp).fillMaxWidth().clearAndSetSemantics {})
                    Spacer(Modifier.height(32.dp))
                    TourTitle("Hi, I’m Pallino!")
                    TourText("Let’s plan a call and explore your day. Everything you try here stays in the tour.")
                }
                TourButton("Start tour") { stage = Stage.Line }
            }
            Stage.Line, Stage.Sheet -> {
                TourBar(1, ::leave)
                val state = remember(read) {
                    PoolUiState(
                        isLoading = false, spaces = listOf(personal),
                        reading = PoolReading(line.text, PoolTarget(personal, read.name), task),
                    )
                }
                PracticeTask(
                    state, line, editing = stage == Stage.Sheet,
                    ready = task.title.isNotBlank() && task.day != null && timeOf(task.time) != null,
                    onChange = { line = it }, onEdit = { stage = Stage.Sheet },
                    onAdd = { focus.clearFocus(); stage = Stage.Pages },
                )
            }
            Stage.Pages -> TourPages(task, read.name, personal, now, onEdit = { stage = Stage.Sheet }, onExit = ::leave)
        }
    }
}

@Composable
internal fun TourBar(step: Int, onExit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Quick tour", color = Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (step > 0) Row(
            Modifier.padding(start = 12.dp).semantics { stateDescription = "Step $step of $STEPS" },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (i in 1..STEPS) Box(
                Modifier.size(if (i == step) 16.dp else 6.dp, 6.dp)
                    .background(if (i <= step) Ink.Accent else Ink.NeutralContainer, CircleShape),
            )
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onExit) { Text("Skip", color = Ink.Text, fontSize = 16.sp) }
    }
}

@Composable
internal fun TourTitle(text: String) = Text(
    text, color = Ink.Text, fontSize = 30.sp, lineHeight = 36.sp, fontFamily = DisplayFamily,
    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
)

@Composable
internal fun TourText(text: String) = Text(
    text, color = Ink.Muted, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
    modifier = Modifier.widthIn(max = 340.dp).padding(top = 10.dp),
)

@Composable
internal fun TourButton(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
        Pill(onClick, Ink.Accent, Modifier.widthIn(max = 400.dp).fillMaxWidth(), height = 56.dp) {
            Spacer(Modifier.weight(1f))
            Text(label, color = Ink.OnAccent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ColumnScope.PracticeTask(
    state: PoolUiState, line: TextFieldValue, editing: Boolean, ready: Boolean,
    onChange: (TextFieldValue) -> Unit, onEdit: () -> Unit, onAdd: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    fun act(action: PoolAction) {
        when (action) {
            is PoolAction.Written -> onChange(action.value)
            PoolAction.Cleared -> onChange(written(""))
            PoolAction.Entered -> if (ready) onAdd()
            else -> Unit
        }
    }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        PallinoMascot(Mood.Calm, Modifier.size(112.dp))
        TourTitle(if (editing) "Make it a task" else "Plan a call")
        TourText(
            if (editing) "Tap the day or time to adjust it. Use the arrow to add your practice task."
            else "You can write or search here. Edit the example, then tap\u00a0+.",
        )
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (!ready) Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).background(Ink.Chip, RoundedCornerShape(16.dp))
                .padding(start = 16.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("For this tour, include a name, day and time.", color = Ink.Text, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            TextButton(onClick = { onChange(written(EXAMPLE)) }) { Text("Use example", color = Ink.Text) }
        }
        if (editing) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
            NewTaskFields(state, line, focus, ::act)
        } else {
            PoolLineBar(state, line, false, focus, remember { SpaceSwitch() }, onTask = onEdit, onSpeak = null, onAction = ::act)
        }
    }
}
