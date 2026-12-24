package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import me.pallino.logic.notes.References
import me.pallino.logic.notes.inlineSegments
import me.pallino.ui.theme.Appearance
import me.pallino.ui.theme.CODE_AS_WRITTEN
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.common.LocalMessages

/** Behind #tags: a translucent shade, so they read on a space colour and on a card alike (lighter on dark cards). */
val TagBg get() = if (Appearance.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)

/**
 * Inline Markdown (**bold**, *italic*, `code`, #tag, links) as styled text. A link is underlined; with [onLink] a tap on
 * it opens it (on a card, which is a button already, it is only underlined).
 */
fun markdownText(s: String, onLink: ((String) -> Unit)? = null, refs: References = References.None): AnnotatedString = buildAnnotatedString {
    inlineSegments(s, refs).forEach { seg ->
        val style = SpanStyle(
            fontWeight = if (seg.bold || seg.tag) FontWeight.Bold else null,
            fontStyle = if (seg.italic) FontStyle.Italic else null,
            textDecoration = if (seg.link != null) TextDecoration.Underline else null,
            fontFamily = if (seg.code) CodeFamily else null,
            fontFeatureSettings = if (seg.code) CODE_AS_WRITTEN else null,
            background = if (seg.tag || seg.code) TagBg else Color.Unspecified,
        )
        val link = seg.link
        if (link != null && onLink != null) {
            withLink(LinkAnnotation.Url(link, TextLinkStyles(style)) { onLink(link) }) { append(seg.text) }
        } else withStyle(style) { append(seg.text) }
    }
}

/** Opens a link of a note in the app that takes it, or says that none can. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val messages = LocalMessages.current
    return remember(uriHandler, messages) {
        { url -> runCatching { uriHandler.openUri(url) }.onFailure { messages?.show("No app can open this link") } }
    }
}

/** Past this a note's text is read off the main thread: a long note opens at once, its blocks a moment after. */
internal const val READ_APART_CHARS = 8 * 1024
