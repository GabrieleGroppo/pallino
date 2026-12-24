package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.BlockKind
import me.pallino.ui.AppIcons
import me.pallino.ui.notes.TagBg
import me.pallino.ui.notes.markdownText
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.ink
import java.time.LocalDate

/** How far a line under another is moved in. */
private val STEP = 12.dp

/** A note as a card: what it is called, how it goes on, and at its foot where it is and when it was last written. */
@Composable
internal fun PoolNoteCard(n: PoolNoteUi, space: Space, today: LocalDate, onOpen: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.Chip).clickable(onClickLabel = "Open", onClick = onOpen).padding(start = 13.dp, end = 13.dp, top = 13.dp, bottom = 11.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
) {
    if (n.head.isNotEmpty()) Text(
        markdownText(n.head), color = Ink.Text, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 5, overflow = TextOverflow.Ellipsis,
    )
    n.blocks.forEach { CardBlock(it) }
    Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SpaceMark(space, 13.dp, if (n.names.isEmpty()) Modifier else Modifier.semantics { contentDescription = space.name })
        Text(
            if (n.names.isEmpty()) space.name else n.names.joinToString(" ") { "#$it" }, color = space.ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        n.day?.let { Text(writtenOn(it, today), color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1) }
    }
}

/** One block of the start of a note, small: enough to know the note by. */
@Composable
private fun CardBlock(b: Block) {
    val words = markdownText(b.text)
    when (b.kind) {
        BlockKind.H1, BlockKind.H2, BlockKind.H3 -> Words(words, ink = Ink.Text, weight = FontWeight.Bold)
        BlockKind.Todo -> Item(b.level, { TodoBox(b.done) }) { Words(words) }
        BlockKind.Task -> Item(0, { Icon(AppIcons.TaskCircle, "Task", tint = Ink.Muted, modifier = Modifier.padding(top = 2.dp).size(16.dp)) }) { Words(words) }
        BlockKind.Bullet -> Item(b.level, { Words(AnnotatedString("•")) }) { Words(words) }
        BlockKind.Numbered -> Item(b.level, { Words(AnnotatedString(b.marker)) }) { Words(words) }
        BlockKind.Quote -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(Ink.Handle))
            Words(words)
        }
        BlockKind.Code -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(TagBg).padding(horizontal = 8.dp, vertical = 5.dp)) { Words(AnnotatedString(b.text), family = CodeFamily) }
        BlockKind.Image -> Words(AnnotatedString(b.text.ifBlank { "Picture" }))
        BlockKind.Paragraph, BlockKind.Rule -> Words(words)
    }
}

@Composable
private fun Words(text: AnnotatedString, ink: Color = Ink.Muted, weight: FontWeight? = null, family: FontFamily? = null) =
    Text(text, color = ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = weight, fontFamily = family, maxLines = 4, overflow = TextOverflow.Ellipsis)

/** A line of a list, [level] steps in, after its [mark]. */
@Composable
private fun Item(level: Int, mark: @Composable () -> Unit, words: @Composable () -> Unit) =
    Row(Modifier.padding(start = STEP * level), horizontalArrangement = Arrangement.spacedBy(7.dp)) { mark(); words() }

/** A to-do's box as the note has it, to look at: it is ticked in the note. */
@Composable
private fun TodoBox(done: Boolean) = Box(
    Modifier.padding(top = 2.5.dp).size(15.dp).then(if (done) Modifier.background(Ink.Muted, RoundedCornerShape(4.dp)) else Modifier.border(1.7.dp, Ink.Muted, RoundedCornerShape(4.dp)))
        .semantics { contentDescription = if (done) "Ticked" else "Not ticked" },
    contentAlignment = Alignment.Center,
) { if (done) Icon(AppIcons.CheckBold, null, tint = Ink.Chip, modifier = Modifier.size(11.dp)) }
