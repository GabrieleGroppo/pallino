package com.gabriele.pallino.ui.focus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalTime
import com.gabriele.pallino.data.settings.PomodoroLengths
import com.gabriele.pallino.logic.focus.PomodoroPhase
import com.gabriele.pallino.logic.focus.countdownLabel
import com.gabriele.pallino.notify.Notifier
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.RoundIconButton
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.NeutralHeader
import com.gabriele.pallino.ui.theme.PomodoroColours

/** What keeps the end of a phase from ringing, on this phone. */
enum class PomodoroWarning { Notifications, ExactAlarms }

/**
 * The Pomodoro page, from the tomato on Focus. The end of a phase rings through a notification, so the page asks for
 * notifications the first time one starts, and says when they (or exact alarms) are off.
 */
@Composable
fun PomodoroRoute(viewModel: PomodoroViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // the phone's settings can change these while the app is away: read them again when it comes back
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose {}
    }
    val warning = remember(checks) {
        when {
            !Notifier.canNotify(context) -> PomodoroWarning.Notifications
            !ReminderAlarms.exact(context) -> PomodoroWarning.ExactAlarms
            else -> null
        }
    }
    fun openNotificationSettings() = context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        checks++
        if (!granted) openNotificationSettings()
    }
    // Android 13+ asks for the permission; with it given, notifications can still be off in the app's settings
    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    PomodoroScreen(
        state,
        onAction = { action ->
            // the first pomodoro asks for notifications, once, as the first reminder does
            if (action == PomodoroAction.Start && needsPermission && !ReminderAlarms.askedForPermission(context)) {
                ReminderAlarms.markAsked(context)
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.onAction(action)
        },
        onBack = onBack,
        warning = warning,
        onFixWarning = {
            when (warning) {
                PomodoroWarning.Notifications ->
                    if (needsPermission) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
                PomodoroWarning.ExactAlarms -> if (Build.VERSION.SDK_INT >= 31) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                }
                null -> Unit
            }
        },
    )
}

@Composable
fun PomodoroScreen(
    state: PomodoroUiState,
    onAction: (PomodoroAction) -> Unit,
    onBack: () -> Unit,
    warning: PomodoroWarning? = null,
    onFixWarning: () -> Unit = {},
) {
    val h = NeutralHeader
    val going = state.phase != null
    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(AppIcons.Back, "Back to Focus", onBack, background = h.fill, tint = h.fg)
            Text("Pomodoro", color = h.fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (state.isLoading) return@Column

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PomodoroRing(state, h, Modifier.widthIn(max = 300.dp).fillMaxWidth(0.82f).aspectRatio(1f))
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(h.fill).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val l = state.lengths
            LengthRow(
                "Focus", l.focusMinutes, h, enabled = !going,
                canLess = l.focusMinutes > PomodoroLengths.FOCUS_RANGE.first, canMore = l.focusMinutes < PomodoroLengths.FOCUS_RANGE.last,
            ) { onAction(PomodoroAction.FocusChanged(it)) }
            LengthRow(
                "Break", l.breakMinutes, h, enabled = !going,
                canLess = l.breakMinutes > PomodoroLengths.BREAK_RANGE.first, canMore = l.breakMinutes < PomodoroLengths.BREAK_RANGE.last,
            ) { onAction(PomodoroAction.BreakChanged(it)) }
        }

        if (warning != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(h.fill)
                    .clickable(role = Role.Button, onClick = onFixWarning).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Bell, null, tint = h.fg, modifier = Modifier.size(18.dp))
                Text(
                    when (warning) {
                        PomodoroWarning.Notifications -> "Notifications are off: the end won't ring"
                        PomodoroWarning.ExactAlarms -> "Without exact alarms the end may ring late"
                    },
                    color = h.fg, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                Text("Allow", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        Controls(state, h, onAction)
    }
}

/** The phase's colour: the tomato's red for the focus, its leaves' green for the break; neutral in low colour. */
private fun phaseColour(phase: PomodoroPhase?, h: Header): Color = when {
    Appearance.lowColour -> h.strong
    phase == PomodoroPhase.Break -> PomodoroColours.Break
    else -> PomodoroColours.Focus
}

/** What is left of the phase, as a ring that empties, with the time in it. */
@Composable
private fun PomodoroRing(state: PomodoroUiState, h: Header, modifier: Modifier) {
    val colour = phaseColour(state.phase, h)
    val track = h.fill
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 14.dp.toPx()
            val inset = width / 2
            val arc = Size(size.width - width, size.height - width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(width))
            drawArc(colour, -90f, 360f * (1f - state.progress), false, Offset(inset, inset), arc, style = Stroke(width, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when (state.phase) {
                    PomodoroPhase.Break -> "Break"
                    else -> "Focus"
                },
                color = h.fg.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.Medium,
            )
            Text(countdownLabel(state.left), color = h.fg, fontSize = 60.sp, lineHeight = 64.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp)
            Text(
                when {
                    state.phase == null -> "Then a ${state.lengths.breakMinutes} min break"
                    !state.running -> "Paused"
                    state.phase == PomodoroPhase.Focus -> "Break at ${state.endsAt?.let(::timeLabel).orEmpty()}"
                    else -> "Focus again at ${state.endsAt?.let(::timeLabel).orEmpty()}"
                },
                color = h.fg.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** "9:05", as the app writes times. */
private fun timeLabel(t: LocalTime) = "%d:%02d".format(t.hour, t.minute)

/** "Focus  − 25 min +": the length of a phase, changed while no pomodoro is going. */
@Composable
private fun LengthRow(label: String, minutes: Int, h: Header, enabled: Boolean, canLess: Boolean, canMore: Boolean, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = h.fg, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        StepButton(AppIcons.Minus, "Shorter ${label.lowercase()}", enabled && canLess, h) { onChange(-1) }
        Text(
            "$minutes min", color = h.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 76.dp).alpha(if (enabled) 1f else 0.6f),
        )
        StepButton(AppIcons.Plus, "Longer ${label.lowercase()}", enabled && canMore, h) { onChange(1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, h: Header, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            // on the card's fill: a second, see-through one shows on the dark header; low colour's is opaque, so the page's
            .background(if (Appearance.lowColour) Ink.Surface else h.fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = h.fg, modifier = Modifier.size(18.dp))
    }
}

/** Start; or Stop, Pause (Resume) and Skip while a pomodoro is going. */
@Composable
private fun Controls(state: PomodoroUiState, h: Header, onAction: (PomodoroAction) -> Unit) {
    if (state.phase == null) {
        MainButton(AppIcons.Play, "Start", h, Modifier.fillMaxWidth()) { onAction(PomodoroAction.Start) }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(AppIcons.Stop, "Stop the pomodoro", { onAction(PomodoroAction.Stop) }, size = 56.dp, background = h.fill, tint = h.fg)
        if (state.running) MainButton(AppIcons.Pause, "Pause", h, Modifier.weight(1f)) { onAction(PomodoroAction.Pause) }
        else MainButton(AppIcons.Play, "Resume", h, Modifier.weight(1f)) { onAction(PomodoroAction.Resume) }
        RoundIconButton(
            AppIcons.Skip, if (state.phase == PomodoroPhase.Focus) "Skip to the break" else "Skip the break",
            { onAction(PomodoroAction.Skip) }, size = 56.dp, background = h.fill, tint = h.fg,
        )
    }
}

@Composable
private fun MainButton(icon: ImageVector, label: String, h: Header, modifier: Modifier, onClick: () -> Unit) {
    Pill(onClick = onClick, background = h.strong, height = 60.dp, startPad = 24.dp, endPad = 28.dp, modifier = modifier) {
        Spacer(Modifier.weight(1f))
        Icon(icon, null, tint = h.onStrong, modifier = Modifier.size(22.dp))
        Text(label, color = h.onStrong, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
    }
}

/**
 * The tomato at the top of Focus: it opens the Pomodoro page, and shows what is left while one is going. [state] is
 * read here only, so the countdown redraws this button and not the page.
 */
@Composable
fun PomodoroButton(state: () -> PomodoroUiState, background: Color, tint: Color, onClick: () -> Unit) {
    val s = state()
    val tomato = if (Appearance.lowColour) AppIcons.TomatoOutline else AppIcons.Tomato
    val tomatoTint = if (Appearance.lowColour) tint else Color.Unspecified
    if (s.phase == null) {
        RoundIconButton(tomato, "Pomodoro", onClick, iconSize = 26.dp, background = background, tint = tomatoTint)
        return
    }
    val left = countdownLabel(s.left)
    val what = if (s.phase == PomodoroPhase.Focus) "focus" else "break"
    Pill(
        onClick = onClick, background = background, height = 44.dp, startPad = 10.dp, endPad = 14.dp,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Pomodoro: $left of the $what left" + if (s.running) "" else ", paused"
        },
    ) {
        Icon(tomato, null, tint = tomatoTint, modifier = Modifier.size(24.dp))
        Text(left, color = tint.copy(alpha = if (s.running) 1f else 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
