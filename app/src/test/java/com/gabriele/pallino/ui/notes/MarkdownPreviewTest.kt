package com.gabriele.pallino.ui.notes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.notes.heavyMath
import com.gabriele.pallino.ui.theme.CODE_AS_WRITTEN
import com.gabriele.pallino.ui.theme.CodeFamily
import com.gabriele.pallino.ui.theme.NeutralHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class MarkdownPreviewTest {
    @get:Rule val rule = createComposeRule()

    private fun shown(text: String) = rule.onNodeWithText(text, substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].first()

    @Test
    fun aLinkShowsItsWordsAndATapOpensItsAddress() {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler { override fun openUri(uri: String) { opened += uri } }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                NotePreview("Read [the docs](https://x.org/a) or www.y.org", NeutralHeader) {}
            }
        }
        rule.onAllNodesWithText("](", substring = true).assertCountEquals(0)
        val text = shown("the docs")
        val links = text.getLinkAnnotations(0, text.length).map { it.item as LinkAnnotation.Url }
        assertEquals(listOf("https://x.org/a", "https://www.y.org"), links.map { it.url })
        links.first().linkInteractionListener!!.onClick(links.first())
        assertEquals(listOf("https://x.org/a"), opened)
    }

    @Test
    fun aCodeBlockShowsItsLinesAsTheyAreWithoutItsFences() {
        rule.setContent { NotePreview("Run:\n```bash\nmake   all # twice\n```", NeutralHeader) {} }
        rule.onNodeWithText("make   all # twice").assertExists()
        rule.onAllNodesWithText("```", substring = true).assertCountEquals(0)
    }

    @Test
    fun aTableShowsItsCellsWithoutItsBars() {
        rule.setContent { NotePreview("| Item | Cost |\n|---|--:|\n| **Room** | 120 |", NeutralHeader) {} }
        listOf("Item", "Cost", "Room", "120").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onAllNodesWithText("|", substring = true).assertCountEquals(0)
    }

    @Test
    fun aNarrowTableTakesTheWidthOfThePage() {
        rule.setContent { NotePreview("| A | B |\n|---|--:|\n| 1 | 2 |", NeutralHeader) {} }
        // the last column is lined up on the right: its cell ends where the page does, less the cell's padding
        val right = rule.onNodeWithText("2").getUnclippedBoundsInRoot().right
        assertEquals(400.dp - 12.dp, right)
    }

    @Test
    fun aFormulaIsDrawnInItsLineAndOnItsOwnLines() {
        rule.setContent { NotePreview("Area \$x^2\$ here\n\$\$\n\\frac{a}{b}\n\$\$", NeutralHeader) {} }
        rule.onNodeWithContentDescription("x squared").assertExists()
        rule.onNodeWithContentDescription("fraction: a over b").assertExists()
        rule.onAllNodesWithText("\$\$", substring = true).assertCountEquals(0)
    }

    @Test
    fun aFormulaInATableAQuoteAndACalloutIsDrawnToo() {
        rule.setContent { NotePreview("| A |\n|---|\n| \$x^2\$ |\n\n> \$y^2\$\n\n> [!TIP] \$z^2\$\n> \$w^2\$", NeutralHeader) {} }
        listOf("x", "y", "z", "w").forEach { rule.onNodeWithContentDescription("$it squared").assertExists() }
    }

    @Test
    fun whatCantBeDrawnShowsAsItIsWritten() {
        val deep = "{".repeat(3000) + "x" + "}".repeat(3000)
        rule.setContent { NotePreview("Broken \$\\frac{\$ here\n\$\$\n$deep\n\$\$", NeutralHeader) {} }
        rule.onNodeWithText("\$\\frac{\$", substring = true).assertExists()
        rule.onNodeWithText(deep).assertExists()
    }

    @Test
    fun aFootnoteStaysAsItIsWrittenAndALinkDefinitionIsNotShown() {
        rule.setContent { NotePreview("Claim[^src] and [docs][d]\n\n[^src]: The source\n[d]: https://x.org", NeutralHeader) {} }
        rule.onNodeWithText("Claim[^src] and docs").assertExists()
        rule.onNodeWithText("[^src]: The source").assertExists()
        rule.onAllNodesWithText("https://x.org", substring = true).assertCountEquals(0)
    }

    @Test
    fun aCalloutShowsItsTitleAndAClosedOneOpensWithATap() {
        rule.setContent { NotePreview("> [!NOTE]\nRemember the keys\n\n> [!faq]- Why?\n> Because", NeutralHeader) {} }
        rule.onNodeWithText("Note").assertExists()
        rule.onNodeWithText("Remember the keys").assertExists()
        rule.onAllNodesWithText("[!", substring = true).assertCountEquals(0)
        // closed at first: its title only
        rule.onAllNodesWithText("Because").assertCountEquals(0)
        rule.onNodeWithText("Why?").performClick()
        rule.onNodeWithText("Because").assertExists()
    }

    @Test
    fun codeIsInATypewriterFontAndStrikeIsCrossedOut() {
        val text = markdownText("`x` ~~y~~")
        assertEquals("x y", text.text)
        fun style(of: String) = text.spanStyles.first { text.text.substring(it.start, it.end) == of }.item
        assertEquals(CodeFamily, style("x").fontFamily)
        assertTrue(style("y").textDecoration!!.contains(TextDecoration.LineThrough))
    }

    @Test
    fun codeShowsItsMarksWithoutLigatures() {
        val text = markdownText("`<!-- x -->` words")
        assertEquals(CODE_AS_WRITTEN, text.spanStyles.first { it.item.fontFamily == CodeFamily }.item.fontFeatureSettings)
        assertEquals(null, text.spanStyles.firstOrNull { text.text.substring(it.start, it.end) == " words" }?.item?.fontFeatureSettings)
    }

    @Test
    fun aQuoteHasABarInsteadOfQuotationMarks() {
        rule.setContent { NotePreview("> Stay hungry\n> stay foolish", NeutralHeader) {} }
        rule.onNodeWithText("Stay hungry\nstay foolish").assertExists()
        rule.onAllNodesWithText("“", substring = true).assertCountEquals(0)
    }

    @Test
    fun aCalloutTakesItsKindsColourAndAnUnknownKindIsANote() {
        assertEquals(CalloutTone.Amber, calloutLook("WARNING").first)
        assertEquals(CalloutTone.Red, calloutLook("CAUTION").first)
        assertEquals(CalloutTone.Green, calloutLook("TIP").first)
        assertEquals(CalloutTone.Blue, calloutLook("WHATEVER").first)
    }

    @Test
    fun onACardALinkIsOnlyUnderlined() {
        // the card is a button already: its links don't take the tap
        val text = markdownText("[the docs](https://x.org/a)")
        assertEquals("the docs", text.text)
        assertTrue(text.getLinkAnnotations(0, text.length).isEmpty())
    }

    @Test
    fun aLongNoteMakesOnlyTheBlocksInSight() {
        val body = heavyMath(150)
        rule.setContent { NotePreview(body, NeutralHeader) {} }
        // read off the main thread: the blocks come a moment after
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Sia ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val made = rule.onAllNodesWithText("Sia ", substring = true).fetchSemanticsNodes().size
        assertTrue("$made blocks made", made < 60)
        rule.onAllNodesWithText("Teorema 800").assertCountEquals(0)
    }

    @Test
    fun aShortNoteIsShownAtOnce() {
        rule.setContent { NotePreview("# Title\n- [ ] milk", NeutralHeader) {} }
        rule.onNodeWithText("milk").assertExists()
    }
}
