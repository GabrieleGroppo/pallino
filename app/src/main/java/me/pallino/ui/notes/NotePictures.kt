package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import me.pallino.data.attachments.Picture
import me.pallino.logic.notes.IMAGE_DIR
import java.io.File

/**
 * Where the pictures of the notes are on this phone, their files and their thumbnails: provided at the root from the
 * app's AttachmentRepository. Null in a screen on its own (a test): a picture is then its room and its caption.
 */
class PictureFiles(val full: (String) -> File, val thumbnail: (String) -> File)

val LocalPictureFiles = staticCompositionLocalOf<PictureFiles?> { null }

/** The room above and below a picture, and between it and its caption. */
internal val PicturePad = 4.dp
internal val CaptionGap = 6.dp
internal val PictureCorner = 12.dp
internal val CaptionStyle: TextStyle get() = NoteText.body.copy(fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)

/** The shape a picture is given until it is known. */
internal const val UNKNOWN_RATIO = 4f / 3f

/** A picture's width over its height, as far as a page shows it. */
internal fun ratioOf(width: Int, height: Int): Float = (width.toFloat() / height).coerceIn(0.3f, 4f)
internal val Picture.ratio: Float? get() = if (width > 0 && height > 0) ratioOf(width, height) else null

/** The file's name of a picture's path in the text ("img/<hash>.webp" → "<hash>.webp"). */
internal fun pictureName(path: String) = path.removePrefix("$IMAGE_DIR/")

/**
 * A picture of a note, as wide as the page, in the room its size keeps (known from [picture], or 4:3 until it is) so
 * nothing moves when it comes; its [caption] under it. Coil reads it off the main thread at the size it is shown. A tap
 * opens it whole. It takes [width] percent of the page, in its middle. [known], its width over its height, when
 * [picture] doesn't say; [onRatio] tells it once it is read. One not on this phone yet (on its way from Pallino Cloud) is its room until it arrives, then read.
 */
@Composable
internal fun NotePicture(
    path: String, caption: String, picture: Picture?, color: Color, width: Int = 100, known: Float? = null, onRatio: (Float) -> Unit = {},
) {
    val files = LocalPictureFiles.current
    val file = remember(files, path) { files?.full?.invoke(pictureName(path)) }
    var open by remember { mutableStateOf(false) }
    val here = picture?.here != false
    val ratio = picture?.ratio ?: known ?: UNKNOWN_RATIO
    Column(
        Modifier.fillMaxWidth().padding(vertical = PicturePad), verticalArrangement = Arrangement.spacedBy(CaptionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // read again once it has arrived: what Coil found missing isn't asked again on its own
        key(here) {
            AsyncImage(
                model = file.takeIf { here },
                contentDescription = caption.ifBlank { "Picture" } + if (here) "" else ", on its way",
                contentScale = ContentScale.Fit,
                onSuccess = { read -> read.result.image.let { if (it.width > 0 && it.height > 0) onRatio(ratioOf(it.width, it.height)) } },
                modifier = Modifier
                    .fillMaxWidth(width / 100f)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(PictureCorner))
                    .background(color.copy(alpha = 0.06f))
                    .clickable(enabled = here, role = Role.Image, onClickLabel = "Open the picture") { open = true },
            )
        }
        if (caption.isNotBlank()) {
            Text(caption, color = color.copy(alpha = 0.8f), style = CaptionStyle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    if (open && file != null) PictureViewer(file, caption) { open = false }
}

/** A picture on a card: its thumbnail, cut to a band, so cards stay short and never read the whole picture. */
@Composable
internal fun CardPicture(path: String, caption: String, color: Color) {
    val files = LocalPictureFiles.current
    val file = remember(files, path) { files?.thumbnail?.invoke(pictureName(path)) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        AsyncImage(
            model = file,
            contentDescription = caption.ifBlank { "Picture" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.06f)),
        )
        if (caption.isNotBlank()) Text(caption, color = color.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * [file] on the whole screen, on black (or [background]: a diagram, which is transparent, on its page's colour): pinch
 * to zoom in, drag to move, a tap to close.
 */
@Composable
internal fun PictureViewer(file: File, caption: String, background: Color = Color.Black, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val zoom = rememberTransformableState { change, pan, _ ->
            scale = (scale * change).coerceIn(1f, 5f)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
        Box(Modifier.fillMaxSize().background(background).clickable(onClickLabel = "Close", onClick = onClose), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = file,
                contentDescription = caption.ifBlank { "Picture" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(zoom)
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            if (caption.isNotBlank()) {
                Text(caption, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp))
            }
        }
    }
}
