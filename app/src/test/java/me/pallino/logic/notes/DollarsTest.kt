package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** "$" while a note is written: the same cases as the web's (dollars.test.ts). */
class DollarsTest {
    /** The line with "|" where the cursor is. */
    private fun typed(s: String) = dollarTyped(s.replaceFirst("|", ""), s.indexOf('|'))
    private fun empty(s: String) = emptyDollars(s.replaceFirst("|", ""), s.indexOf('|'))

    @Test
    fun itClosesItselfWhereAFormulaCanStart() {
        listOf("|", "so |", "so | is", "(|)", "- |", "\$a\$ and |", "costs \$5 and |", "an open ` and |")
            .forEach { assertEquals(it, DollarTyped.Pair, typed(it)) }
    }

    @Test
    fun itIsOneCharacterByAWordAfterABackslashInCodeAndClosingByHand() {
        listOf("US|", "|word", "\\|", "`a |`", "`a |b`", "\$x|", "\$\$x|", "\$\$|").forEach { assertNull(it, typed(it)) }
    }

    @Test
    fun itGoesOverTheOneThatClosesTheFormula() {
        listOf("\$x|\$", "\$\$x|\$\$", "\$\$x\$|\$", "\$\\alpha |\$ is", "\$\$|\$\$").forEach { assertEquals(it, DollarTyped.Over, typed(it)) }
    }

    @Test
    fun twiceItIsABlockOnALineOfItsOwnABiggerPairAmongWords() {
        assertEquals(DollarTyped.Block, typed("\$|\$"))
        assertEquals(DollarTyped.Block, typed("  \$|\$"))
        assertEquals(DollarTyped.Pair, typed("so \$|\$"))
        assertEquals(DollarTyped.Pair, typed("- \$|\$"))
    }

    @Test
    fun itIsTakenAwayWithItsPairWhileThereIsNothingInIt() {
        listOf("\$|\$", "a \$|\$ b", "\$\$|\$\$").forEach { assertTrue(it, empty(it)) }
        listOf("\$x|\$", "\$x\$|", "\$x\$|\$y\$", "|\$", "\\\$|\$", "\$\$|\$").forEach { assertFalse(it, empty(it)) }
    }

    /** [text] typed a character at a time on a line, the pairs put as the editor puts them; the block's "$$|$$" on one line. */
    private fun type(text: String): String {
        val line = StringBuilder()
        text.forEachIndexed { at, c ->
            val does = if (c == '$') dollarTyped(line.toString(), at) else null
            when {
                does == DollarTyped.Pair || does == DollarTyped.Block -> line.insert(at, "$$")
                c == ' ' && priceDollar(line.toString(), at) -> line.setCharAt(at, ' ')
                does != DollarTyped.Over -> line.insert(at, c)
            }
        }
        return line.toString()
    }

    @Test
    fun wholeFormulasAndAmountsStayAsTheyAreTyped() {
        listOf(
            "so \$x\$ is", "\$x\$", "\$x\$ and \$y\$", "\$x\$, \$y\$; (\$z\$).", "\$\$x\$\$", "so \$\$x + y\$\$ is", "\$\\frac{a}{b}\$ is", "\$2 + 3\$", "\$2x\$ is", "\$2\$ is",
            "costs \$5 and more", "from \$5 to \$10 or so", "\$5, \$6 and \$7 all", "it is \$1,000.50. Then", "`\$a \$x` b", "US\$ 5", "\\\$5 is", "\$a\$\$b\$", "\$\\\$5\$ is",
        ).forEach { assertEquals(it, type(it)) }
    }

    @Test
    fun whateverIsTypedIsThereAllTheTextsOfSevenCharacters() {
        val chars = charArrayOf('a', '5', ' ', '$', '\\', '`')
        var all = 1
        repeat(7) { all *= chars.size }
        val left = Regex("^\\$?\\$?$")
        for (n in 0 until all) {
            var k = n
            val s = buildString { repeat(7) { append(chars[k % chars.size]); k /= chars.size } }
            val line = type(s)
            // what was typed is before the cursor; after it, at most the marks that close it
            if (!line.startsWith(s) || !left.matches(line.substring(s.length))) fail("\"$s\" became \"$line\"")
        }
    }
}
