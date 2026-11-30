package com.gabriele.pallino.ui.profile

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.calendar.PhoneCalendar
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Ink

/**
 * Profile → Timeline: which of the phone's calendars Timeline shows. Without access, a row that asks for it; once it
 * has been refused, the row opens Pallino's page in the phone's settings, the only place left to allow it. With it, a
 * row that says which are shown and opens the list of them, by account, and closes it: a phone can have many.
 */
@Composable
internal fun TimelineCalendarsCard(
    access: Boolean,
    calendars: List<PhoneCalendar>,
    shown: Set<CalendarId>,
    /** Android answered, or may have: read access and the calendars again. */
    onAccessChanged: () -> Unit,
    onShown: (CalendarId, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        onAccessChanged()
    }
    if (!access) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Ink.Chip)
                .clickable(role = Role.Button) {
                    if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                    else ask.launch(Manifest.permission.READ_CALENDAR)
                }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Cal, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Your calendars on Timeline", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (refused) "Pallino can't read the calendars. Tap to allow it in the phone's settings, under Permissions."
                    else "The events of the calendars on this phone, beside your tasks, so the free time is the real one. Pallino only reads them.",
                    color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (calendars.isEmpty()) Modifier
                    else Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Hide the calendars" else "Show the calendars") { open = !open },
                )
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (open) 4.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Cal, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Calendars on Timeline", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    when {
                        calendars.isEmpty() -> "There are no calendars on this phone yet. Add an account with a calendar in the phone's settings."
                        open -> "Their events show on Timeline beside your tasks, and the time they take isn't free. Pallino only reads them."
                        else -> shownSummary(calendars, shown)
                    },
                    color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
            if (calendars.isNotEmpty()) Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
        }
        AnimatedVisibility(open && calendars.isNotEmpty()) {
            CalendarList(calendars, shown, onShown)
        }
    }
}

/** Which calendars are shown, closed: "Work and Family · 2 of 5", or that none are yet. */
private fun shownSummary(calendars: List<PhoneCalendar>, shown: Set<CalendarId>): String {
    val names = calendars.filter { it.id in shown }.map { it.name }
    if (names.isEmpty()) return "None yet. Tap to choose them."
    val which = when (names.size) {
        1 -> names[0]
        2 -> "${names[0]} and ${names[1]}"
        else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
    }
    return "$which · ${names.size} of ${calendars.size}"
}

/** Each account's calendars, ticked when Timeline shows them. */
@Composable
private fun CalendarList(calendars: List<PhoneCalendar>, shown: Set<CalendarId>, onShown: (CalendarId, Boolean) -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        calendars.groupBy { it.account }.forEach { (account, mine) ->
            if (account.isNotBlank()) Text(
                account, color = Ink.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp),
            )
            mine.forEach { c ->
                val on = c.id in shown
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = on, role = Role.Checkbox) { onShown(c.id, it) }
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(12.dp).background(if (c.color == 0) Ink.Faint else Color(c.color).copy(alpha = 1f), CircleShape))
                    Text(c.name, color = Ink.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Checkbox(
                        checked = on, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = Ink.Accent, checkmarkColor = Ink.OnAccent),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}
