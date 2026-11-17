package com.gabriele.pallino.data

import com.gabriele.pallino.logic.notes.heavyMath
import com.gabriele.pallino.logic.notes.heavyProse
import com.gabriele.pallino.logic.notes.ordinaryNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

val HEAVY_SPACE = SpaceId("5e0a1c2d-0000-4000-8000-0000000000f1")
val HEAVY_MATH = NoteId("6f1b2c3d-0000-4000-8000-0000000000f1")
val HEAVY_PROSE = NoteId("6f1b2c3d-0000-4000-8000-0000000000f2")

/** Space "Prova": 30 notes of about 1 KB, then the two heavy ones (150 KB of formulas, 150 KB of prose). */
fun heavyDemoNotes(): List<Note> =
    listOf(
        Note(HEAVY_MATH, HEAVY_SPACE, "Analisi – appunti", heavyMath(150)),
        Note(HEAVY_PROSE, HEAVY_SPACE, "Storia – appunti lunghi", heavyProse(150)),
    ) + (1..30).map { n ->
        Note(NoteId("6f1b2c3d-0000-4000-8000-%012d".format(n)), HEAVY_SPACE, "Nota $n", ordinaryNote(n))
    }

/**
 * demo/pallino-heavy.json, the heavy notes of docs/PERFORMANCE.md to import on a device for measuring. After changing
 * the generators, write it again with: WRITE_DEMO=1 ./gradlew testPlayDebugUnitTest --tests '*HeavyDemoFileTest*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HeavyDemoFileTest {
    private val file = File("../demo/pallino-heavy.json")

    private fun heavyStore(): DataEditor =
        editor().apply { replaceAll(emptyList(), heavyDemoNotes(), null, listOf(Space("Prova", 3, id = HEAVY_SPACE))) }

    @Test
    fun theHeavyFileIsTheGeneratedNotes() {
        val store = heavyStore()
        if (System.getenv("WRITE_DEMO") == "1") file.writeText(Backup.write(store, withSettings = false) + "\n")
        val heavy = Backup.read(file.readText())
        assertNull(heavy.settings) // importing it keeps the user and the preferences
        assertEquals(store.spaces, heavy.spaces)
        assertEquals(store.notes, heavy.notes)
        assertEquals(32, heavy.notes.size)
        assertEquals(heavyMath(150), heavy.notes.single { it.id == HEAVY_MATH }.body)
        assertEquals(heavyProse(150), heavy.notes.single { it.id == HEAVY_PROSE }.body)
        assertTrue(heavy.notes.filter { it.id != HEAVY_MATH && it.id != HEAVY_PROSE }.all { it.body.length in 1024..1300 })
    }
}
