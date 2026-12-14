package com.gabriele.pallino.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.displayFamily
import com.gabriele.pallino.ui.theme.label
import com.gabriele.pallino.ui.theme.preview
import com.gabriele.pallino.ui.theme.uiFamily

/**
 * The themes in Profile, each a small page of itself (in light or dark, as the app is now): a title in its typeface,
 * a line and a chip in its colours; [current] ringed. [themes] are the ones the phone can show, in a row that scrolls
 * sideways when they don't fit.
 */
@Composable
internal fun ThemePicker(themes: List<AppTheme>, current: AppTheme, onPick: (AppTheme) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text("Theme", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(
                "The app's colours and typefaces. Material You takes the colours from your wallpaper; Fireworks puts every space's colour on its headers, cards and notes.",
                color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            themes.forEach { theme ->
                val on = theme == current
                val p = theme.preview(Appearance.dark)
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.width(84.dp).clip(shape).selectable(selected = on, role = Role.RadioButton) { onPick(theme) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .clip(shape)
                            .background(p.surface)
                            .border(if (on) 2.5.dp else 1.dp, if (on) Ink.Accent else Ink.Handle, shape)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Aa", color = p.text, fontSize = 24.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = theme.displayFamily)
                        Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(p.text.copy(alpha = 0.35f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(26.dp).height(12.dp).clip(CircleShape).background(p.accent))
                            Box(Modifier.width(20.dp).height(12.dp).clip(CircleShape).background(p.chip))
                            Box(Modifier.size(12.dp).clip(CircleShape).background(p.header))
                        }
                    }
                    Text(
                        theme.label, color = Ink.Text, fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontFamily = theme.uiFamily,
                    )
                }
            }
        }
    }
}
