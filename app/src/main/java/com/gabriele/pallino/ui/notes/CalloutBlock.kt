package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.notes.Block
import com.gabriele.pallino.logic.notes.Callout
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Appearance

/**
 * The colour of a kind of callout, as a box with dark text in the light theme and a deep one with light text in the
 * dark theme: like ==highlight==, it reads on every space's colour. [accent] is its title, icon and edge.
 */
internal enum class CalloutTone(
    private val lightBg: Long, private val lightAccent: Long,
    private val darkBg: Long, private val darkAccent: Long,
) {
    Blue(0xFFE6EEFF, 0xFF1E5BD6, 0xFF1B2740, 0xFF8DB4FF),
    Green(0xFFE3F4E8, 0xFF1C7A3A, 0xFF16301F, 0xFF7CD39A),
    Purple(0xFFF0E8FF, 0xFF6B3CC9, 0xFF271F40, 0xFFC2A5FF),
    Amber(0xFFFFF1D9, 0xFF955600, 0xFF35290F, 0xFFFFC46B),
    Red(0xFFFDE6E6, 0xFFC0302B, 0xFF3A1A1A, 0xFFFF8F87),
    Teal(0xFFDEF3F2, 0xFF00756A, 0xFF12302F, 0xFF70D5CA),
    Grey(0xFFEFEFF3, 0xFF4A4A55, 0xFF26262D, 0xFFC4C4CF);

    val bg: Color get() = Color(if (Appearance.dark) darkBg else lightBg)
    val accent: Color get() = Color(if (Appearance.dark) darkAccent else lightAccent)
    val text: Color get() = if (Appearance.dark) Color(0xFFEDEDF2) else Color(0xFF1B1B21)
}

/** A kind's colour and icon: GitHub's five, Obsidian's others under their names, any other as a note. */
internal fun calloutLook(kind: String): Pair<CalloutTone, ImageVector> = when (kind) {
    "TIP", "HINT" -> CalloutTone.Green to AppIcons.Lightbulb
    "SUCCESS", "CHECK", "DONE" -> CalloutTone.Green to AppIcons.Success
    "IMPORTANT" -> CalloutTone.Purple to AppIcons.Important
    "EXAMPLE" -> CalloutTone.Purple to AppIcons.Bullets
    "WARNING", "ATTENTION" -> CalloutTone.Amber to AppIcons.Warning
    "QUESTION", "HELP", "FAQ" -> CalloutTone.Amber to AppIcons.Question
    "CAUTION", "DANGER", "ERROR", "FAILURE", "FAIL", "MISSING", "BUG" -> CalloutTone.Red to AppIcons.Danger
    "ABSTRACT", "SUMMARY", "TLDR" -> CalloutTone.Teal to AppIcons.NoteDoc
    "QUOTE", "CITE" -> CalloutTone.Grey to AppIcons.Quote
    "TODO" -> CalloutTone.Blue to AppIcons.ListCheck
    else -> CalloutTone.Blue to AppIcons.Info
}

/** A callout's title: the one written after its kind, or the kind's name ("WARNING" is "Warning"). */
internal fun calloutTitle(c: Callout) = c.title.ifBlank { c.kind.lowercase().replaceFirstChar { it.uppercase() }.replace('-', ' ') }

/**
 * A callout ("> [!TIP] Title"): a box in its kind's colour with an edge on the left, its icon and title, then its
 * text. One written "[!TIP]-" starts closed and "[!TIP]+" open: a tap on the title opens and closes it.
 */
@Composable
internal fun CalloutBlock(b: Block, c: Callout, md: (String) -> AnnotatedString) {
    var open by remember(b.line, c.fold) { mutableStateOf(c.fold != '-') }
    val (tone, icon) = calloutLook(c.kind)
    Row(
        Modifier
            .padding(start = 28.dp * b.level)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(tone.bg),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(tone.accent))
        Column(
            Modifier.weight(1f).padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                if (c.fold == null) Modifier else Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (open) "Close" else "Open") { open = !open },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, null, tint = tone.accent, modifier = Modifier.size(18.dp))
                NoteLine(
                    remember(c, md) { md(calloutTitle(c)) }, tone.accent, style = NoteText.body, fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false),
                )
                if (c.fold != null) {
                    Icon(AppIcons.ChevronDown, if (open) "Close" else "Open", tint = tone.accent, modifier = Modifier.size(16.dp).rotate(if (open) 180f else 0f))
                }
            }
            if (open && b.text.isNotBlank()) NoteLine(remember(b.text, md) { md(quoteLines(b.text)) }, tone.text, style = NoteText.body)
        }
    }
}
