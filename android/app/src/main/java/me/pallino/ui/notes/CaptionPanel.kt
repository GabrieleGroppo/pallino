package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.PictureLine
import me.pallino.ui.AppIcons
import me.pallino.ui.RoundIconButton
import me.pallino.ui.theme.Header

/** The words under [picture] (null: closed), written in a panel from the top of the page; closing it keeps them ([onDone]). */
@Composable
internal fun CaptionPanel(picture: PictureLine?, h: Header, onDone: (PictureLine, String) -> Unit) {
    // the last one opened, so that it goes away as it came
    var last by remember { mutableStateOf(picture) }
    if (picture != null) last = picture
    val shown = last ?: return
    var words by remember(shown) { mutableStateOf(TextFieldValue(shown.caption, TextRange(shown.caption.length))) }
    fun done() {
        picture?.let { onDone(it, words.text) }
    }
    TopPanel(open = picture != null, h, onDismiss = ::done) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Words under the picture", color = h.fg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            RoundIconButton(AppIcons.Check, "Done", ::done, size = 40.dp, iconSize = 18.dp, background = h.strong, tint = h.onStrong)
        }
        val focus = remember(shown) { FocusRequester() }
        LaunchedEffect(shown) { runCatching { focus.requestFocus() } }
        BasicTextField(
            words, { words = it },
            modifier = Modifier.focusRequester(focus).fillMaxWidth().semantics { contentDescription = "Caption" },
            textStyle = NoteText.body.copy(color = h.fg),
            cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner -> Box(Modifier.fillMaxWidth().background(h.fill, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) { inner() } },
        )
    }
}
