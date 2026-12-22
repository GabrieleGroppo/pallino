package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the bar over the keyboard writes in a note, as the web's bar does (format.test.ts there). A text is written with
 * its selection between ‹ and ›: "a ‹word› b", and a cursor "a ‹›b".
 */
class MarkdownFormatTest {
    private fun read(s: String): Triple<String, Int, Int> {
        val from = s.indexOf('‹')
        val to = s.indexOf('›') - 1
        return Triple(s.replace("‹", "").replace("›", ""), from, to)
    }

    private fun shown(text: String, e: FormatEdit): String {
        val next = text.substring(0, e.from) + e.insert + text.substring(e.to)
        return next.substring(0, e.start) + "‹" + next.substring(e.start, e.end) + "›" + next.substring(e.end)
    }

    private fun shown(f: FormattedText) = f.text.substring(0, f.start) + "‹" + f.text.substring(f.start, f.end) + "›" + f.text.substring(f.end)

    private fun mark(s: String, m: FormatMark) = read(s).let { (t, a, b) -> shown(t, toggleMark(t, a, b, m)) }
    private fun lines(s: String, k: LineKind) = read(s).let { (t, a, b) -> shown(t, toggleLines(t, a, b, k)) }
    private fun command(s: String, c: FormatCommand) = read(s).let { (t, a, b) -> shown(formatText(t, a, b, c)) }

    @Test fun marksGoAroundTheWordsSelectedAndOffAgain() {
        assertEquals("a **‹word›** b", mark("a ‹word› b", FormatMark.Bold))
        assertEquals("a ‹word› b", mark("a **‹word›** b", FormatMark.Bold))
        assertEquals("a ‹word› b", mark("a ‹**word**› b", FormatMark.Bold))
        assertEquals("a *‹word›* b", mark("a ‹word› b", FormatMark.Italic))
        assertEquals("a _‹word›_ b", mark("a ‹word› b", FormatMark.Underline))
        assertEquals("a ==‹word›== b", mark("a ‹word› b", FormatMark.Highlight))
        assertEquals("a ‹word› b", mark("a ~~‹word›~~ b", FormatMark.Strike))
        assertEquals("a ‹word› b", mark("a `‹word›` b", FormatMark.Code))
    }

    @Test fun marksAreOneInsideTheOtherAndEachTakenOffAlone() {
        assertEquals("***‹word›***", mark("**‹word›**", FormatMark.Italic))
        assertEquals("**‹word›**", mark("***‹word›***", FormatMark.Italic))
        assertEquals("*‹word›*", mark("***‹word›***", FormatMark.Bold))
        assertEquals("***‹word›***", mark("*‹word›*", FormatMark.Bold))
        assertEquals("==**‹word›**==", mark("==‹word›==", FormatMark.Bold))
    }

    @Test fun withNothingSelectedAMarkIsTheWordOfTheCursorOrAPairToWriteIn() {
        assertEquals("a **wo‹›rd** b", mark("a wo‹›rd b", FormatMark.Bold))
        assertEquals("a **‹›** b", mark("a ‹› b", FormatMark.Bold))
        assertEquals("a ‹› b", mark("a **‹›** b", FormatMark.Bold))
        assertEquals("a two wo‹›rds b", mark("a **two wo‹›rds** b", FormatMark.Bold))
        assertEquals("==‹›==", mark("‹›", FormatMark.Highlight))
    }

    @Test fun marksEndWithTheirLineAndLeaveWhatStartsIt() {
        assertEquals("- [ ] **‹one**\n- [ ] **two›**", mark("‹- [ ] one\n- [ ] two›", FormatMark.Bold))
        assertEquals("- [ ] ‹one\n- [ ] two›", mark("- [ ] ‹**one**\n- [ ] **two**›", FormatMark.Bold))
        // some have it, some don't: all have it
        assertEquals("‹**one**\n**two›**", mark("‹**one**\ntwo›", FormatMark.Bold))
    }

    @Test fun marksAreNotInSnakeCaseNorWhatABackslashOrCodeKeeps() {
        assertEquals(emptySet<FormatMark>(), marksAt("a snake_case_name b", 10, 10))
        assertEquals(emptySet<FormatMark>(), marksAt("a \\*not\\* b", 5, 5))
        assertEquals(setOf(FormatMark.Code), marksAt("a `**not**` b", 7, 7))
        assertEquals(setOf(FormatMark.Bold, FormatMark.Italic), marksAt("a ***both*** b", 6, 6))
        assertEquals(emptySet<FormatMark>(), marksAt("* a list * of stars", 6, 6))
    }

    @Test fun whatStartsALineIsPutChangedAndTakenOff() {
        assertEquals("## wo‹›rd", lines("wo‹›rd", LineKind.H2))
        assertEquals("wo‹›rd", lines("## wo‹›rd", LineKind.H2))
        assertEquals("# wo‹›rd", lines("## wo‹›rd", LineKind.H1))
        assertEquals("wo‹›rd", lines("### wo‹›rd", LineKind.Text))
        assertEquals("- [ ] wo‹›rd", lines("- wo‹›rd", LineKind.Todo))
        assertEquals("- wo‹›rd", lines("- [x] wo‹›rd", LineKind.Bullet))
        assertEquals("- [ ] ‹›", lines("‹›", LineKind.Todo))
    }

    @Test fun everyLineSelectedTakesItNumbersCountThemAndEmptyOnesStayEmpty() {
        assertEquals("1. ‹one\n\n2. two›", lines("‹one\n\ntwo›", LineKind.Number))
        assertEquals("1. ‹one\n2. two›", lines("‹- one\n- two›", LineKind.Number))
        assertEquals("‹one\ntwo›", lines("‹1. one\n2. two›", LineKind.Number))
        assertEquals("- ‹one\n- two›", lines("‹- one\ntwo›", LineKind.Bullet))
        // a ticked box stays ticked when the others become to-dos
        assertEquals("- [x] ‹one\n- [ ] two›", lines("‹- [x] one\ntwo›", LineKind.Todo))
    }

    @Test fun aLineKeepsTheIndentOfAListAndWhatIsQuoted() {
        assertEquals("  - [ ] wo‹›rd", lines("  - wo‹›rd", LineKind.Todo))
        assertEquals("> - wo‹›rd", lines("> wo‹›rd", LineKind.Bullet))
        assertEquals("> ‹one\n> \n> two›", lines("‹one\n\ntwo›", LineKind.Quote))
        assertEquals("‹one\ntwo›", lines("‹> one\n> two›", LineKind.Quote))
    }

    @Test fun whatALineIsIsKnown() {
        assertEquals(
            listOf(LineKind.H1, LineKind.H2, LineKind.H3, LineKind.Bullet, LineKind.Bullet, LineKind.Number, LineKind.Todo, LineKind.Todo, LineKind.Quote, LineKind.Text, LineKind.Text, LineKind.Text),
            listOf("# a", "## a", "##### a", "- a", "* a", "1. a", "- [ ] a", "- [x] a", "> a", "a", "#tag", "-a").map(::lineKind),
        )
    }

    @Test fun aLinkWaitsForItsAddressOrForItsWords() {
        fun at(s: String) = read(s).let { (t, a, b) -> shown(t, linkEdit(t, a, b)) }
        assertEquals("see [the page](‹https://›) now", at("see ‹the page› now"))
        assertEquals("see [‹›](https://example.com/a) now", at("see ‹https://example.com/a› now"))
        assertEquals("see [‹›](https://) now", at("see ‹› now"))
    }

    @Test fun aPictureIsOnALineOfItsOwnTheCursorAfterIt() {
        fun at(line: String, before: String?, after: String?) = shown(line, insertBlock(line, before, after, "![](img/x.webp)"))
        assertEquals("![](img/x.webp)\n‹›", at("", null, null))
        assertEquals("words\n\n![](img/x.webp)\n‹›\n", at("words", null, "more"))
        assertEquals("\n![](img/x.webp)\n‹›", at("- ", "one", ""))
    }

    @Test fun aBlockHasTheEmptyLinesItNeedsAroundIt() {
        fun at(line: String, before: String?, after: String?, b: FormatBlock) = shown(line, blockEdit(line, before, after, b))
        assertEquals("| ‹Column› | Column |\n| --- | --- |\n|  |  |\n", at("", null, null, FormatBlock.Table))
        assertEquals("\n| ‹Column› | Column |\n| --- | --- |\n|  |  |\n", at("", "words", "more", FormatBlock.Table))
        assertEquals("words\n\n| ‹Column› | Column |\n| --- | --- |\n|  |  |", at("words", null, "", FormatBlock.Table))
        assertEquals("words\n\n---\n‹›", at("words", null, null, FormatBlock.Rule))
        assertEquals("```\n‹x = 1›\n```\n", at("x = 1", null, null, FormatBlock.Code))
        assertEquals("$$\n‹›\n$$\n", at("", "", null, FormatBlock.Formula))
        assertEquals("\n| ‹Column› | Column |\n| --- | --- |\n|  |  |\n", at("- [ ] ", "- [ ] one", null, FormatBlock.Table))
        assertEquals("\n> [!NOTE]\n> mind this‹›\n", at("mind this", "words", null, FormatBlock.Callout))
    }

    @Test fun aCommandReadsOnlyTheLinesTheSelectionTouches() {
        assertEquals("one\n## t‹›wo\nthree", command("one\nt‹›wo\nthree", FormatCommand.Line(LineKind.H2)))
        // a selection ending at the start of a line doesn't take that line
        assertEquals("- ‹one›\ntwo", command("‹one\n›two", FormatCommand.Line(LineKind.Bullet)))
        assertEquals("one\n**‹two›**\nthree", command("one\n‹two›\nthree", FormatCommand.Mark(FormatMark.Bold)))
        // a block sees the lines around it
        assertEquals("one\n\n| ‹Column› | Column |\n| --- | --- |\n|  |  |\n\nthree", command("one\n‹›\nthree", FormatCommand.Block(FormatBlock.Table)))
        assertEquals("one\n\n![](img/a.webp)\n‹›\n\nthree", command("one‹›\nthree", FormatCommand.Insert("![](img/a.webp)")))
    }

    @Test fun linesGoFurtherInAndOutByTwoSpaces() {
        assertEquals("  - o‹ne\n    - tw›o", command("- o‹ne\n  - tw›o", FormatCommand.Indent(more = true)))
        assertEquals("- o‹ne\n  - tw›o", command("  - o‹ne\n    - tw›o", FormatCommand.Indent(more = false)))
        // a line at the margin stays there; a tab counts to the next four
        assertEquals("‹one›", command("‹one›", FormatCommand.Indent(more = false)))
        assertEquals("  - ‹›x", command("\t- ‹›x", FormatCommand.Indent(more = false)))
        // a cursor in the indent goes out with it
        assertEquals("  ‹›- x", command("   ‹› - x", FormatCommand.Indent(more = false)))
    }

    @Test fun theStateIsTheLineOfTheCursorAndTheMarksItIsIn() {
        assertEquals(FormatState(LineKind.H2, setOf(FormatMark.Bold)), formatState("one\n## a **bold** b", 12, 12))
        assertEquals(FormatState(LineKind.Text), formatState("one\n## a", 2, 2))
    }

    /** [marked] with the words selected in marks, still selected. */
    private fun wrap(marked: String, open: String, close: String = open): String {
        val (t, a, b) = read(marked)
        val w = wrapSelection(t, a, b, open, close) ?: return t
        return shown(t, FormatEdit(a, b, w.replacement, a + w.start, a + w.end))
    }

    @Test fun marksTypedOverWordsGoAroundThem() {
        assertEquals("a *‹word›* here", wrap("a ‹word› here", "*"))
        assertEquals("a **‹word›** here", wrap("a *‹word›* here", "*"))
        assertEquals("==‹two words›==", wrap("‹two words›", "=="))
        assertEquals("see [‹docs›]", wrap("see ‹docs›", "[", "]"))
    }

    @Test fun marksTypedOverWordsLeaveTheSpacesAtTheirEndsOut() {
        assertEquals("a **‹word›** here", wrap("a ‹word ›here", "**"))
        assertEquals("a _‹word›_ here", wrap("a‹ word› here", "_"))
        assertEquals("a   b", wrap("a‹   ›b", "*"))
    }

    @Test fun marksTypedOverLinesGoAfterWhatStartsEachOne() {
        assertEquals("- **‹milk**\n- [ ] **eggs**\n> **said**\n## **Title›**", wrap("‹- milk\n- [ ] eggs\n> said\n## Title›", "**"))
        assertEquals("one `‹two`\n\n`three›` four", wrap("one ‹two\n\nthree› four", "`"))
        assertEquals("> [!TIP]- **‹Title**\n> **Words›**", wrap("‹> [!TIP]- Title\n> Words›", "**"))
    }
}
