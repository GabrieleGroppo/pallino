package com.gabriele.pallino.data.attachments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build

/**
 * Reads a picture already near the size it is wanted at, never whole: what the note pictures and the profile photo
 * share. From Android 9 it is turned upright as its camera says; older phones show it as stored.
 */
object ImageReduction {
    /** The picture at [uri] with its long side at most [maxSide], or null when it can't be read or has more than [maxPixels]. */
    fun decode(context: Context, uri: Uri, maxSide: Int, maxPixels: Long = AttachmentRepository.MAX_PIXELS): Bitmap? =
        if (Build.VERSION.SDK_INT >= 28) {
            var tooBig = false
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                if (w.toLong() * h > maxPixels) {
                    tooBig = true
                    decoder.setTargetSize(1, 1)
                } else {
                    val long = maxOf(w, h)
                    if (long > maxSide) decoder.setTargetSize((w.toLong() * maxSide / long).toInt().coerceAtLeast(1), (h.toLong() * maxSide / long).toInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            if (tooBig) null else bitmap
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outWidth.toLong() * bounds.outHeight > maxPixels) null
            else {
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.let { b ->
                    val long = maxOf(b.width, b.height)
                    if (long <= maxSide) b
                    else Bitmap.createScaledBitmap(b, (b.width.toLong() * maxSide / long).toInt(), (b.height.toLong() * maxSide / long).toInt(), true)
                }
            }
        }

    /** [bitmap] with its long side at most [side]. */
    fun scaled(bitmap: Bitmap, side: Int): Bitmap {
        val long = maxOf(bitmap.width, bitmap.height)
        if (long <= side) return bitmap
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width.toLong() * side / long).toInt().coerceAtLeast(1), (bitmap.height.toLong() * side / long).toInt().coerceAtLeast(1), true)
    }

    /** [bitmap] as WebP of [quality], with nothing but its pixels. */
    @Suppress("DEPRECATION")
    fun webp(bitmap: Bitmap, quality: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        return java.io.ByteArrayOutputStream().also { bitmap.compress(format, quality, it) }.toByteArray()
    }
}
