package com.gabriele.pallino.data.attachments

import java.io.File

/**
 * A picture of the notes: its file's name in img/ ("<hash>.webp") and its size, which keeps its room before it is read
 * (0 when it isn't known yet). [here]: its file is on this phone; one that isn't is on its way from Pallino Cloud, or
 * nowhere to be had.
 */
data class Picture(val file: String, val width: Int, val height: Int, val here: Boolean = true)

/**
 * The pictures the notes show ("![words](img/<hash>.webp)", docs/PERFORMANCE.md point 15): files named by the SHA-256
 * of their bytes, so the same picture in two notes is one file and a file never changes.
 */
interface AttachmentRepository {
    /**
     * The picture at [uri] (one the user picked) made at most [MAX_SIDE] px on its long side and WebP, without what its
     * camera wrote in it (place, time); its file and thumbnail are kept. Null when it can't be read, or is too big to.
     */
    suspend fun addImage(uri: String): Picture?

    /** Keeps [bytes] as the picture [file] ("<hash>.<ext>", from an imported zip). False when they aren't that hash. */
    suspend fun addFile(file: String, bytes: ByteArray): Boolean

    /** The bytes of [file], for an export; null when this phone hasn't it. */
    suspend fun bytes(file: String): ByteArray?

    /** The sizes of those of [files] this phone has, by name. */
    suspend fun sizes(files: Collection<String>): Map<String, Picture>

    /** Where [file] is, and its thumbnail ([THUMB_SIDE] px): what the screens load, off the main thread. */
    fun location(file: String): File
    fun thumbnail(file: String): File

    /**
     * Forgets the pictures no note and no trash entry shows, [KEEP_DAYS] days after they came (a note put back from the
     * trash finds its pictures; one just added and not yet saved isn't lost). How many went.
     */
    suspend fun forgetUnused(): Int

    companion object {
        const val MAX_SIDE = 2048
        const val THUMB_SIDE = 320
        const val KEEP_DAYS = 3L
        /** A picture bigger than this many pixels isn't read at all. */
        const val MAX_PIXELS = 200_000_000L
    }
}
