package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What of Tidy Markdown's answer is taken: the same cases as the web's (tidyMarkdown.test.ts). */
class TidyMarkdownTest {
    // a note of one's own, its words on lines of their own under the items
    private val messy = """Algoritmo ${'$'}O\log n${'$'}
1. Si inizializza un intervallo ${'$'}[L, R]${'$'} uguale a ${'$'}[1, n]${'$'}

  - **(a)** ${'$'}P < S'${'$'} con ${'$'}S'${'$'} prefisso di ${'$'}S[p]${'$'}-suffisso  
     si ripete **2)** ponendo ${'$'}[L, R] = [L, p - 1]${'$'}
    - **(c)** ${'$'}P${'$'} è prefisso di ${'$'}S[p]${'$'}-suffisso  
       ${'$'}\Rightarrow P${'$'} occorre in posizione ${'$'}S[p]${'$'}"""
    private val tidy = """Algoritmo ${'$'}O\log n${'$'}

1. Si inizializza un intervallo ${'$'}[L, R]${'$'} uguale a ${'$'}[1, n]${'$'}
  - **(a)** ${'$'}P < S'${'$'} con ${'$'}S'${'$'} prefisso di ${'$'}S[p]${'$'}-suffisso si ripete **2)** ponendo ${'$'}[L, R] = [L, p - 1]${'$'}
  - **(c)** ${'$'}P${'$'} è prefisso di ${'$'}S[p]${'$'}-suffisso ${'$'}\Rightarrow P${'$'} occorre in posizione ${'$'}S[p]${'$'}"""

    @Test
    fun aNoteLaidOutAnotherWayIsTaken() {
        assertEquals(tidy, tidiedNote(tidy, messy))
        assertTrue(sameNote("#Title\n* one\n• two\n-[X] done\n1) a", "# Title\n\n- one\n- two\n- [x] done\n\n1. a"))
        assertTrue(sameNote("a **b", "a **b**"))
        assertEquals("a", tidiedNote("a\n\n", "a"))
        assertEquals("a\n", tidiedNote("a\r\n", "a\n"))
    }

    @Test
    fun otherWordsFormulasCodeLinksAndOrderAreRefused() {
        listOf(
            "teh cat" to "the cat",
            "one two" to "one",
            "one" to "one two",
            "- a\n- b" to "- b\n- a",
            "in 2026" to "in 2027",
            "\$a < b\$" to "\$a > b\$",
            "\$a - b\$" to "\$a b\$",
            "\$x_1\$" to "\$x1\$",
            "```py\nif a:\n  b\n```" to "```py\nif a:\nb\n```",
            "[a](https://x.y/z)" to "[a](https://x.y/w)",
            "![](img/ab.webp)\nw" to "w",
            "a (b)?" to "a b",
        ).forEach { (from, to) ->
            assertFalse("$from → $to", sameNote(from, to))
            assertNull("$from → $to", tidiedNote(to, from))
        }
    }
}
