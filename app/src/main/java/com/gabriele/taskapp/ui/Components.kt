package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.Ink

/** Translucent black used for controls drawn on a space colour. */
val OnColorFill = Color.Black.copy(alpha = 0.18f)

@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    background: Color = OnColorFill,
    tint: Color = Color.White,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Pill-shaped button: rounded row with a background, used for chips and nav items. */
@Composable
fun Pill(
    onClick: (() -> Unit)?,
    background: Color,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    radius: Dp = height / 2,
    startPad: Dp = 16.dp,
    endPad: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(background, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = startPad, end = endPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

enum class NavTab { Add, Tasks, Notes }

/** Bottom navigation: Add (Capture), Tasks and Notes. */
@Composable
fun BottomNav(
    selected: NavTab,
    activeBg: Color,
    activeFg: Color,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItem("Add", AppIcons.Plus, selected == NavTab.Add, activeBg, activeFg) { onSelect(NavTab.Add) }
        NavItem("Tasks", AppIcons.ListCheck, selected == NavTab.Tasks, activeBg, activeFg) { onSelect(NavTab.Tasks) }
        NavItem("Notes", AppIcons.NoteDoc, selected == NavTab.Notes, activeBg, activeFg) { onSelect(NavTab.Notes) }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, on: Boolean, activeBg: Color, activeFg: Color, onClick: () -> Unit) {
    Pill(onClick = onClick, background = if (on) activeBg else Color.Transparent, startPad = 18.dp, endPad = 18.dp) {
        val fg = if (on) activeFg else Ink.Muted
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}
