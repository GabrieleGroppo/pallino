package com.gabriele.pallino.data.attachments.local

import android.content.Context
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import com.gabriele.pallino.data.attachments.AttachmentRepository
import com.gabriele.pallino.data.attachments.AttachmentRepository.Companion.KEEP_DAYS
import com.gabriele.pallino.data.attachments.AttachmentRepository.Companion.MAX_SIDE
import com.gabriele.pallino.data.attachments.AttachmentRepository.Companion.THUMB_SIDE
import com.gabriele.pallino.data.attachments.ImageReduction
import com.gabriele.pallino.data.attachments.Picture
import com.gabriele.pallino.data.local.AttachmentEntity
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.logProblem
import com.gabriele.pallino.logic.notes.IMAGE_DIR
import com.gabriele.pallino.logic.notes.imageHash
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration

/**
 * [AttachmentRepository] on the app's files (img/ and img/thumb/) and the attachments table of [data]. A file is
 * written once, under the hash of its bytes, through a temporary one: a picture is there whole or not at all.
 */
class LocalAttachmentRepository(
    private val context: Context,
    private val data: RoomStore,
    private val clock: Clock = Clock.systemUTC(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AttachmentRepository {
    private val folder get() = File(context.filesDir, IMAGE_DIR)
    private val thumbs get() = File(folder, "thumb")

    override fun location(file: String) = File(folder, file)
    override fun thumbnail(file: String) = File(thumbs, imageHash(file) + ".webp")

    override suspend fun addImage(uri: String): Picture? = withContext(io) {
        val bitmap = runCatching { ImageReduction.decode(context, uri.toUri(), MAX_SIDE) }
            .onFailure { logProblem("reading a picture", it) }.getOrNull() ?: return@withContext null
        val bytes = ImageReduction.webp(bitmap, QUALITY)
        val file = sha256(bytes) + ".webp"
        write(location(file), bytes)
        write(thumbnail(file), ImageReduction.webp(ImageReduction.scaled(bitmap, THUMB_SIDE), THUMB_QUALITY))
        record(file, "image/webp", bitmap.width, bitmap.height, bytes.size.toLong())
    }

    override suspend fun addFile(file: String, bytes: ByteArray): Boolean = withContext(io) {
        if (sha256(bytes) != imageHash(file)) return@withContext false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return@withContext false
        write(location(file), bytes)
        if (!thumbnail(file).exists()) {
            val sample = generateSequence(1) { it * 2 }.first { maxOf(bounds.outWidth, bounds.outHeight) / it <= THUMB_SIDE * 2 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.let {
                write(thumbnail(file), ImageReduction.webp(ImageReduction.scaled(it, THUMB_SIDE), THUMB_QUALITY))
            }
        }
        record(file, bounds.outMimeType ?: "image/*", bounds.outWidth, bounds.outHeight, bytes.size.toLong())
        true
    }

    override suspend fun bytes(file: String): ByteArray? = withContext(io) { location(file).takeIf { it.isFile }?.readBytes() }

    override suspend fun sizes(files: Collection<String>): Map<String, Picture> {
        if (files.isEmpty()) return emptyMap()
        val byHash = files.associateBy(::imageHash)
        return data.attachments(byHash.keys).mapNotNull { a -> byHash[a.hash]?.let { it to Picture(it, a.width, a.height) } }.toMap()
    }

    override suspend fun forgetUnused(): Int = withContext(io) {
        val before = clock.instant().minus(Duration.ofDays(KEEP_DAYS))
        val gone = data.unusedAttachments(before.toString())
        gone.forEach { hash ->
            folder.listFiles { f -> f.isFile && f.name.startsWith("$hash.") }?.forEach { it.delete() }
            File(thumbs, "$hash.webp").delete()
        }
        data.forgetAttachments(gone)
        // a file with no row (a write cut short), as old
        val known = data.attachments(folder.listFiles()?.filter { it.isFile }?.map { imageHash(it.name) }.orEmpty()).mapTo(HashSet()) { it.hash }
        folder.listFiles { f -> f.isFile && imageHash(f.name) !in known && f.lastModified() < before.toEpochMilli() }?.forEach { it.delete() }
        gone.size
    }

    private suspend fun record(file: String, mime: String, width: Int, height: Int, bytes: Long): Picture {
        data.saveAttachment(AttachmentEntity(imageHash(file), mime, width, height, bytes, clock.instant().toString()))
        return Picture(file, width, height)
    }

    /** [bytes] as [target], unless it is there already: the same name is the same bytes. */
    private fun write(target: File, bytes: ByteArray) {
        if (target.exists()) return
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) tmp.delete()
    }

    private companion object {
        const val QUALITY = 85
        const val THUMB_QUALITY = 80

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
