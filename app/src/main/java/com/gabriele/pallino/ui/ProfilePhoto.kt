package com.gabriele.pallino.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.core.graphics.scale
import androidx.compose.foundation.layout.size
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
import com.gabriele.pallino.data.orNullLogged

/**
 * The profile photo: a square JPEG of [SIZE] px in the app's files, shown in Profile and on Add's profile button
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
        val picture = runCatching { decode(context, uri) }.getOrNull() ?: return false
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

    /** A picture, turned upright (from Android 9: older ones show as stored), already near [SIZE] to spare memory. */
    private fun decode(context: Context, uri: Uri): Bitmap? =
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val side = minOf(info.size.width, info.size.height)
                if (side > SIZE * 2) decoder.setTargetSampleSize(side / (SIZE * 2))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val side = minOf(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, side / (SIZE * 2)) }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
}

/** The profile photo in a circle of [size], or nothing when there is none (the caller shows the initials). */
@Composable
fun ProfilePhotoImage(size: Dp): Boolean {
    val img = ProfilePhoto.image ?: return false
    Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    return true
}
