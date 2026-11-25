package com.gabriele.pallino.data.ai.local

import android.content.Context
import android.graphics.Bitmap
import androidx.core.net.toUri
import com.gabriele.pallino.data.attachments.ImageReduction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * A photo the user picked as a JPEG to send for its text: at most [MAX_SIDE] px on its long side, upright, and with
 * nothing but its pixels (no place or time from the camera). Null when it can't be read.
 */
class PhotoJpeg(context: Context) {
    private val context = context.applicationContext

    suspend operator fun invoke(uri: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            ImageReduction.decode(context, uri.toUri(), MAX_SIDE)?.let { bitmap ->
                ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
            }
        }.getOrNull()
    }

    private companion object {
        /** Enough for a page of small print, a few hundred KB. */
        const val MAX_SIDE = 2048
        const val QUALITY = 88
    }
}
