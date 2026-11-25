package com.gabriele.pallino.data.diagrams

import com.gabriele.pallino.data.diagrams.local.DiagramCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The diagrams kept once drawn: by what they depend on, whole, and within their room. */
class DiagramCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private val look = DiagramLook(ink = 0xFF000000.toInt(), fill = 0xFFEEEEEE.toInt(), paper = 0xFFFFFFFF.toInt(), accent = 0xFF3366CC.toInt())
    private fun cache(dir: File = folder.root, maxBytes: Long = DiagramCache.MAX_BYTES, engine: String = "mermaid-test") = DiagramCache(dir, engine, maxBytes)

    @Test
    fun aDiagramWrittenIsReadBackWithItsSizeByAnotherRun() {
        val dir = folder.newFolder("diagrams")
        val key = cache(dir).key("flowchart TD\n A-->B", look, 2f)
        cache(dir).write(key, byteArrayOf(1, 2, 3), 120, 80)
        val read = cache(dir).read(key)!!
        assertEquals(120, read.width)
        assertEquals(80, read.height)
        assertEquals(listOf<Byte>(1, 2, 3), read.file.readBytes().toList())
        // nothing half written is left about
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".part") })
    }

    @Test
    fun theKeyChangesWithTheTextTheLookTheScaleAndTheEngine() {
        val c = cache()
        val key = c.key("pie", look, 2f)
        assertEquals(key, cache().key("pie", look, 2f))
        assertNotEquals(key, c.key("pie ", look, 2f))
        assertNotEquals(key, c.key("pie", look.copy(ink = 0xFF111111.toInt()), 2f))
        assertNotEquals(key, c.key("pie", look.copy(accent = 0xFF111111.toInt()), 2f))
        assertNotEquals(key, c.key("pie", look, 3f))
        assertNotEquals(key, cache(engine = "mermaid-next").key("pie", look, 2f))
        assertTrue(key.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun aPictureWithoutItsSizeIsNotThere() {
        val c = cache()
        val key = c.key("pie", look, 1f)
        File(folder.root, "$key.png").writeBytes(byteArrayOf(1))
        assertNull(c.read(key))
        File(folder.root, "$key.size").writeText("not a size")
        assertNull(c.read(key))
    }

    @Test
    fun whatCantBeDrawnIsRememberedInMemoryOnly() {
        val c = cache()
        val key = c.key("flowchart TD\n A -->", look, 1f)
        c.remember(key, DiagramResult.Failed("Parse error on line 2"))
        assertEquals(DiagramResult.Failed("Parse error on line 2"), c.remembered(key))
        assertNull(cache().remembered(key))
        assertNull(c.read(key))
    }

    @Test
    fun pastItsRoomTheLeastLatelyUsedGoFirst() {
        val c = cache(maxBytes = 1000)
        val keys = (0 until 4).map { c.key("graph $it", look, 1f) }
        keys.forEachIndexed { i, k ->
            c.write(k, ByteArray(300), 10, 10)
            File(folder.root, "$k.png").setLastModified(1_000_000L * (i + 1))
        }
        // the fourth went past 1000 bytes: the oldest went, down to three quarters, and never the one just written
        val left = keys.filter { File(folder.root, "$it.png").exists() }
        assertFalse(File(folder.root, "${keys[0]}.png").exists())
        assertFalse(File(folder.root, "${keys[0]}.size").exists())
        assertTrue(keys[3] in left)
        assertTrue(left.sumOf { File(folder.root, "$it.png").length() } <= 1000)
        assertNull(c.read(keys[0]))
    }
}
