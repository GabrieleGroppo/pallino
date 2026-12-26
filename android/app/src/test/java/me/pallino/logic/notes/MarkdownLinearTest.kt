package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What reads code blocks takes time in step with the text, not with the text times its blocks: many of them
 * don't slow Enter or the tags down. The results are pinned to the ones of the version before.
 */
class MarkdownLinearTest {
    /** Tables and formulas, which are text, comments, fences of every kind, one left open at the end. */
    private val mixed = buildString {
        repeat(40) { i ->
            append("| a | \$x|y\$ | `c|d` |\n|---|---|---|\n| $i | \$\\frac{1}{$i}\$ | e\\|f |\n\n")
            append("<!-- comment $i -->text after <!-- another\nline --> end #tag$i\n")
            append("````\ncode ``` $i <!-- kept -->\n````\n~~~kotlin\n  val x = $i // #no\n~~~\n")
            append("\$\$\na_$i #no\n\$\$\n\$\$ b $i \$\$\n  ```\n  indented $i\n  ```\n[d$i]: https://x.org/$i\n")
        }
        append("```\nunclosed #yes\n")
    }

    private val inputs = listOf(heavyMath(20), heavyProse(20), mixed, "", "\n", "```", "\$\$\n\$\$", "| a |\n|---|\n| \$x|y\$ \\| `|` |")

    /** A block of code every few lines. */
    private fun heavyCode(kb: Int) = heavyMath(kb).replace("\$\$", "```")

    private fun fences(f: List<Fence>) = f.map { listOf(it.open, it.close, it.info, it.indent) }

    @Test
    fun theResultsAreTheSameAsBefore() {
        inputs.forEach { text ->
            val lines = text.split('\n')
            assertEquals(fences(Before.fencesIn(lines)), fences(fencesIn(lines)))
            assertEquals(fences(Before.fencesIn(lines, openEnded = true)), fences(fencesIn(lines, openEnded = true)))
            assertEquals(Before.fencedLines(text).toList(), fencedLines(text).toList())
            assertEquals(Before.fencedLines(text, openEnded = true).toList(), fencedLines(text, openEnded = true).toList())
            assertEquals(Before.proseOnly(text), proseOnly(text))
            assertEquals(Before.withoutMarkdownComments(text), withoutMarkdownComments(text))
        }
    }

    @Test
    fun aLongTextIsReadInLinearTime() {
        // warm up the JIT and the regexes, as a phone has after the first notes
        fencedLines(heavyCode(20)); proseOnly(heavyCode(20)); parseBlocks(heavyCode(20))
        fun ns(f: () -> Unit): Long {
            val start = System.nanoTime()
            f()
            return System.nanoTime() - start
        }
        // the best of three, each on a text of its own (MarkdownText keeps the ones it has read): a pause of the
        // machine only adds time, so the shortest run is the work itself
        fun best(kb: Int): List<Long> {
            val runs = (1..3).map { k ->
                val text = heavyCode(kb) + "\n".repeat(k)
                listOf(ns { fencedLines(text) }, ns { proseOnly(text) }, ns { parseBlocks(text) })
            }
            return List(3) { i -> runs.minOf { it[i] } }
        }
        val small = best(50)
        val large = best(500)
        // ten times the text in about ten times the time, on any machine; with the text times its blocks it was a
        // hundred times and more. Under a millisecond the clock says little, so that counts as one.
        val names = listOf("fencedLines", "proseOnly", "parseBlocks")
        val report = names.indices.joinToString { i -> "${names[i]} ${small[i] / 1000} → ${large[i] / 1000} µs" }
        names.indices.forEach { i -> assertTrue(report, large[i] < 30 * maxOf(small[i], 1_000_000)) }
    }

    /** The functions as they were before they were made linear, to compare with. */
    private object Before {
        private val fenceOpenRe = Regex("""^([ \t]*)(`{3,}|~{3,})[ \t]*([^\s`]*)[^`]*$""")

        fun fencesIn(lines: List<String>, openEnded: Boolean = false): List<Fence> {
            val out = mutableListOf<Fence>()
            var i = 0
            while (i < lines.size) {
                val open = fenceOpenRe.matchEntire(lines[i])
                if (open == null) {
                    i++
                    continue
                }
                val mark = open.groupValues[2]
                val closeRe = Regex("^[ \\t]*" + Regex.escape(mark.take(1)) + "{" + mark.length + ",}[ \\t]*$")
                val close = (i + 1 until lines.size).firstOrNull { closeRe.matches(lines[it]) }
                when {
                    close != null -> {
                        out += Fence(i, close, open.groupValues[3], open.groupValues[1].length)
                        i = close + 1
                    }
                    openEnded -> {
                        out += Fence(i, lines.size, open.groupValues[3], open.groupValues[1].length)
                        i = lines.size
                    }
                    else -> i++
                }
            }
            return out
        }

        fun fencedLines(text: String, openEnded: Boolean = false): Set<Int> =
            fencesIn(text.split('\n'), openEnded).flatMap { it.open..minOf(it.close, text.count { c -> c == '\n' }) }.toSet()

        fun proseOnly(text: String): String {
            val lines = text.split('\n')
            val fences = fencesIn(lines)
            val gone = lines.indices.filter { i -> fences.any { i in it } || isLinkDefinition(lines[i]) }.toSet()
            val outside = if (gone.isEmpty()) text
            else lines.mapIndexed { i, l -> if (i in gone) " ".repeat(l.length) else l }.joinToString("\n")
            val ranges = opaqueRanges(outside, noteReferences(text))
            if (ranges.isEmpty()) return outside
            val out = StringBuilder(outside)
            ranges.forEach { r -> for (i in r) if (out[i] != '\n') out.setCharAt(i, ' ') }
            return out.toString()
        }

        fun withoutMarkdownComments(body: String): String {
            if ("<!--" !in body) return body
            val lines = body.split('\n')
            val fenced = fencesIn(lines)
            val search = if (fenced.isEmpty()) body
            else lines.mapIndexed { i, l -> if (fenced.any { i in it }) " ".repeat(l.length) else l }.joinToString("\n")
            val opaque = mutableMapOf<Int, List<IntRange>>()
            fun isOpaqueAt(at: Int): Boolean {
                val start = search.lastIndexOf('\n', at) + 1
                val ranges = opaque.getOrPut(start) { opaqueRanges(search.substring(start, search.indexOf('\n', at).takeIf { it >= 0 } ?: search.length)) }
                return ranges.binarySearch { r -> if (at - start < r.first) 1 else if (at - start > r.last) -1 else 0 } >= 0
            }
            val out = StringBuilder()
            var kept = 0
            var from = 0
            while (true) {
                val open = search.indexOf("<!--", from)
                val close = if (open < 0) -1 else search.indexOf("-->", open + 4)
                if (close < 0) break
                from = open + 4
                if (isOpaqueAt(open)) continue
                out.append(body, kept, open)
                repeat(body.substring(open, close).count { it == '\n' }) { out.append('\n') }
                from = close + 3
                kept = if (out.endsWith(' ') && body.getOrNull(from) == ' ') from + 1 else from
            }
            return out.append(body, kept, body.length).toString()
        }
    }
}
