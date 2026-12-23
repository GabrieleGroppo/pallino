package me.pallino.ui.notes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import me.pallino.logic.notes.heavyMath
import me.pallino.ui.theme.CODE_AS_WRITTEN
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.NeutralHeader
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
    fun aFootnoteStaysAsItIsWrittenAndALinkDefinitionIsNotShown() {
        rule.setContent { NotePreview("Claim[^src] and [docs][d]\n\n[^src]: The source\n[d]: https://x.org", NeutralHeader) {} }
        rule.onNodeWithText("Claim[^src] and docs").assertExists()
        rule.onNodeWithText("[^src]: The source").assertExists()
        rule.onAllNodesWithText("https://x.org", substring = true).assertCountEquals(0)
    }

    @Test
    fun codeIsInATypewriterFont() {
        val text = markdownText("`x` **y**")
        assertEquals("x y", text.text)
        fun style(of: String) = text.spanStyles.first { text.text.substring(it.start, it.end) == of }.item
        assertEquals(CodeFamily, style("x").fontFamily)
        assertEquals(FontWeight.Bold, style("y").fontWeight)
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

    @Test
    fun aTableAndAFormulaAreShownAsTheyAreWritten() {
        rule.setContent { NotePreview("| Item | Cost |\n|---|--:|\n| Room | 120 |\n\nArea \$x^2\$ here", NeutralHeader) {} }
        rule.onNodeWithText("| Room | 120 |", substring = true).assertExists()
        rule.onNodeWithText("Area \$x^2\$ here").assertExists()
    }
}
