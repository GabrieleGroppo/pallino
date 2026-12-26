package me.pallino.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.core.graphics.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.theme.Ink
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import java.io.File
import java.nio.file.Files
import me.pallino.data.orNullLogged
import me.pallino.data.attachments.ImageReduction

/**
 * The profile photo: a square JPEG of [SIZE] px in the app's files, shown in Profile and on the button of the user's page
 * instead of the initials. It stays on the phone: backups don't carry it.
 */
object ProfilePhoto {
    private const val FILE = "profile.jpg"
    private const val SIZE = 512

    var image by mutableStateOf<ImageBitmap?>(null)
        private set
    private var loaded = false

    /** Reads the saved photo, once per process. */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        image = File(context.filesDir, FILE).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }

    /** The picture at [uri], cut to its middle square and made small, becomes the photo. False when it can't be read. Slow: off the main thread. */
    fun save(context: Context, uri: Uri): Boolean {
        val picture = runCatching { ImageReduction.decode(context, uri, SIZE * 2) }.orNullLogged("reading a profile photo") ?: return false
        val side = minOf(picture.width, picture.height)
        val square = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
        val small = if (side > SIZE) square.scale(SIZE, SIZE) else square
        val file = File(context.filesDir, FILE)
        val ok = runCatching { file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 90, it) } }.orNullLogged("saving the profile photo") == true
        if (ok) {
            image = small.asImageBitmap()
            loaded = true
        }
        return ok
    }

    /** Back to the initials. */
    fun remove(context: Context) {
        Files.deleteIfExists(File(context.filesDir, FILE).toPath())
        image = null
    }

}

/** The profile photo in a circle of [size], or nothing when there is none (the caller shows the initials). */
@Composable
fun ProfilePhotoImage(size: Dp): Boolean {
    val img = ProfilePhoto.image ?: return false
    Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    return true
}

/** The user's photo, or their initials, as a button: their page. */
@Composable
fun ProfileButton(initials: String, onClick: () -> Unit, description: String = "Profile", action: String = "Open Profile") {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(38.dp).background(Ink.NeutralContainer, CircleShape), contentAlignment = Alignment.Center) {
            if (!ProfilePhotoImage(38.dp)) Text(initials, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
