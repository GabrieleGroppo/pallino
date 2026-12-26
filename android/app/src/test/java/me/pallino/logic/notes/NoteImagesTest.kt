package me.pallino.logic.notes

import me.pallino.data.Backup
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.logic.NoteFormat
import me.pallino.logic.notesFromZip
import me.pallino.logic.notesZip
import me.pallino.logic.picturesFromZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures in a note: what is a picture, what its caption is, and what goes with it in and out of a zip. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteImagesTest {
    private val hash = "3f9a" + "0".repeat(60)
    private val file = "$hash.webp"

    @Test
    fun aPictureAloneOnItsLineIsABlockWithItsWordsAsCaption() {
        val b = parseBlocks("Al mare:\n\n![Micio sulla sabbia](img/$file)\n\nDopo").single { it.kind == BlockKind.Image }
        assertEquals("Micio sulla sabbia", b.text)
        assertEquals("img/$file", b.marker)
        assertEquals(2, b.line)
        assertEquals("", parseBlocks("![](img/$file)").single().text)
    }

    @Test
    fun elsewhereItIsWhatItWasBefore() {
        // in a sentence, a link; from the web, a link to tap; in code, code; in a list, an item
        assertEquals(BlockKind.Paragraph, parseBlocks("see ![x](img/$file) here").single().kind)
        assertEquals(BlockKind.Paragraph, parseBlocks("![x](https://example.org/a.png)").single().kind)
        assertEquals(BlockKind.Code, parseBlocks("```\n![x](img/$file)\n```").single().kind)
        assertEquals(BlockKind.Bullet, parseBlocks("- ![x](img/$file)").single().kind)
        assertEquals(BlockKind.Paragraph, parseBlocks("![x](img/notahash.webp)").single().kind)
    }

    @Test
    fun aCaptionWithBracketsGoesAndComesBack() {
        val line = imageLine(file, "a [b] c\\d")
        val b = parseBlocks(line).single()
        assertEquals(BlockKind.Image, b.kind)
        assertEquals("a [b] c\\d", b.text)
    }

    @Test
    fun aWidthIsOfItsPlaceAndGoesWithThePictureOnly() {
        val original = "  " + imageLine(file, "Drawings [1]") + "  "
        val small = resizePicture(original, 38)
        val medium = resizePicture(small, 60)
        assertEquals("  ![Drawings \\[1\\]](img/$file) <!-- pallino: width=38% -->  ", small)
        assertEquals(listOf(38, 60, 100), parseBlocks("$small\n$medium\n$original").map { it.width })
        assertEquals(original, resizePicture(medium, 100))
        assertEquals("  Drawings [1]  ", withoutImages(small))
        // as narrow as a fifth of the page, as wide as all of it
        assertEquals(20, parseBlocks(resizePicture(imageLine(file), -80)).single().width)
        assertEquals("See " + imageLine(file), resizePicture("See " + imageLine(file), 50))
    }

    @Test
    fun thePictureAtAPlaceIsResizedAndTakenAway() {
        val line = imageLine(file)
        val text = "one\n$line\ntwo\n$line"
        assertEquals("one\n" + resizePicture(line, 50) + "\ntwo\n$line", withPictureWidth(text, 4, 50))
        assertEquals("one\ntwo\n$line", withoutPicture(text, 4))
        assertEquals("one\n$line\ntwo", withoutPicture(text, text.length))
        assertEquals(text, withoutPicture(text, 0))
    }

    @Test
    fun theFilesATextShowsAndTheTextWithoutThem() {
        val other = "ab" + "1".repeat(62) + ".png"
        val text = "![one](img/$file)\nwords ![two](img/$other) and ![one again](img/$file)"
        assertEquals(listOf(file, other), imageFiles(text))
        assertEquals("one\nwords two and one again", withoutImages(text))
        assertEquals(emptyList<String>(), imageFiles("no pictures"))
    }

    @Test
    fun aZipOfNotesCarriesTheirPicturesAndBringsThemBack() {
        val bytes = byteArrayOf(1, 2, 3)
        val note = Note(NoteId("n"), SpaceId("s"), "Al mare", "![Micio](img/$file)")
        val zip = notesZip(listOf(note), emptyList(), NoteFormat.Markdown) { if (it == file) bytes else null }
        assertEquals(listOf("![Micio](img/$file)"), notesFromZip(zip).map { it.body })
        assertArrayEquals(bytes, picturesFromZip(zip)[file])
    }

    @Test
    fun aBackupWithPicturesIsAZipAndOneWithoutStaysJson() {
        assertNull(Backup.file("""{"format":"pallino","notes":[]}""") { null })
        val json = """{"format":"pallino-backup","version":9,"notes":[{"body":"![](img/$file)"}]}"""
        val zip = Backup.file(json) { byteArrayOf(9) }!!
        assertEquals(json, Backup.fromZip(zip))
        assertArrayEquals(byteArrayOf(9), picturesFromZip(zip)[file])
    }
}
