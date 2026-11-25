package com.gabriele.pallino.data.diagrams.local

import com.gabriele.pallino.data.diagrams.DiagramLook
import com.gabriele.pallino.data.diagrams.DiagramResult
import java.io.File
import java.security.MessageDigest

/**
 * The diagrams drawn already: in memory, what this process has seen (diagrams and the reasons some can't be drawn), and
 * in [dir] the PNGs, each with its size next to it ("<key>.png", "<key>.size"), up to [maxBytes] in all, the ones used
 * least lately going first. The key is the SHA-256 of what the picture depends on, [engine] included: a new Mermaid
 * draws again. Files only; the caller keeps it off the main thread.
 */
internal class DiagramCache(private val dir: File, private val engine: String, private val maxBytes: Long = MAX_BYTES) {
    private val memory = object : LinkedHashMap<String, DiagramResult>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DiagramResult>) = size > MEMORY_ENTRIES
    }

    /** The key of [source] drawn in [look] at [scale] pixels per dp. */
    fun key(source: String, look: DiagramLook, scale: Float): String {
        val what = "$engine\n$scale\n${look.ink} ${look.fill} ${look.paper} ${look.accent}\n$source"
        return MessageDigest.getInstance("SHA-256").digest(what.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** What this process knows of [key] already, without reading a file. */
    @Synchronized
    fun remembered(key: String): DiagramResult? = memory[key]

    @Synchronized
    fun remember(key: String, result: DiagramResult) {
        memory[key] = result
    }

    /** The PNG of [key] kept in [dir], or null; one read is the latest used. */
    fun read(key: String): DiagramResult.Drawn? {
        val png = File(dir, "$key.png")
        val size = File(dir, "$key.size")
        if (!png.isFile || !size.isFile) return null
        val (w, h) = size.readText().trim().split(' ').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return null
        if (w <= 0 || h <= 0) return null
        png.setLastModified(System.currentTimeMillis())
        return DiagramResult.Drawn(png, w, h).also { remember(key, it) }
    }

    /** Keeps [png] as the picture of [key], [width] × [height] dp, then makes room if [dir] holds too much. */
    fun write(key: String, png: ByteArray, width: Int, height: Int): DiagramResult.Drawn {
        dir.mkdirs()
        val file = File(dir, "$key.png")
        // written whole or not at all: a file cut by a crash would be a broken picture for good
        val part = File(dir, "$key.png.part")
        part.writeBytes(png)
        if (!part.renameTo(file)) {
            file.delete()
            part.renameTo(file)
        }
        File(dir, "$key.size").writeText("$width $height")
        trim(keep = file)
        return DiagramResult.Drawn(file, width, height).also { remember(key, it) }
    }

    /** Down to three quarters of [maxBytes], the least lately used first, when [dir] holds more; never [keep]. */
    private fun trim(keep: File) {
        val pngs = dir.listFiles { f -> f.name.endsWith(".png") }.orEmpty()
        var total = pngs.sumOf { it.length() }
        if (total <= maxBytes) return
        for (f in pngs.sortedBy { it.lastModified() }) {
            if (total <= maxBytes * 3 / 4) break
            if (f == keep) continue
            total -= f.length()
            val key = f.name.removeSuffix(".png")
            f.delete()
            File(dir, "$key.size").delete()
            synchronized(this) { memory.remove(key) }
        }
    }

    companion object {
        const val MAX_BYTES = 40L * 1024 * 1024
        private const val MEMORY_ENTRIES = 200
    }
}
