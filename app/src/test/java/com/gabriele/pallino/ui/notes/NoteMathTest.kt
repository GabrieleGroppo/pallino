package com.gabriele.pallino.ui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteMathTest {
    @Test
    fun aRealFormulaFits() {
        assertTrue(formulaFits("\\int_0^\\infty e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2}"))
        assertTrue(formulaFits("\\begin{pmatrix}" + "a & b \\\\ ".repeat(50) + "\\end{pmatrix}"))
    }

    @Test
    fun whatWouldOverflowTheStackDoesnt() {
        assertFalse(formulaFits("{".repeat(101)))
        assertFalse(formulaFits("\\sqrt".repeat(501)))
        assertFalse(formulaFits("a".repeat(4001)))
        assertTrue(formulaFits("{".repeat(100) + "x" + "}".repeat(100)))
    }

    @Test
    fun bracesSideBySideAreNotDeep() {
        assertTrue(formulaFits("{a}".repeat(500)))
    }
}
