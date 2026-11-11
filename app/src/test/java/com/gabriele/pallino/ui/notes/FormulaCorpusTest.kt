package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.logic.notes.inlineSegments
import com.hrm.latex.parser.LatexParser
import com.hrm.latex.parser.ParseDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The formulas Pallino guarantees (src/test/resources/formulas/corpus.tex, docs/FORMULAS.md): written between "$", each
 * is a formula, fits the limits, and the Android engine reads it without an error or a command it doesn't know. The
 * web version runs the same file through KaTeX.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormulaCorpusTest {
    private val corpus: List<String> = javaClass.getResource("/formulas/corpus.tex")!!.readText()
        .lines().filter { it.isNotBlank() && !it.startsWith("%") }

    @Test
    fun theCorpusHasAFewHundredFormulas() = assertTrue(corpus.size.toString(), corpus.size >= 180)

    @Test
    fun eachIsAFormulaBetweenDollars() {
        val notFound = corpus.filter { f -> inlineSegments("see \$$f\$ here").filter { it.math }.map { it.text } != listOf(f) }
        assertEquals(emptyList<String>(), notFound)
    }

    @Test
    fun eachFitsTheLimits() = assertEquals(emptyList<String>(), corpus.filterNot(::formulaFits))

    @Test
    fun theEngineReadsEachWithoutErrors() {
        val problems = corpus.mapNotNull { f ->
            val result = LatexParser().parseWithDiagnostics("\\textstyle $f")
            result.diagnostics
                .filter { it.severity == ParseDiagnostic.Severity.ERROR || it.category == ParseDiagnostic.Category.UNKNOWN_COMMAND }
                .takeIf { it.isNotEmpty() }
                ?.let { d -> "$f: " + d.joinToString { it.message } }
        }
        assertEquals(emptyList<String>(), problems)
    }
}
