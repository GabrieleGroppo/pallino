package com.gabriele.pallino.logic.notes

/**
 * Heavy notes, the same for every test and for demo/pallino-heavy.json (HeavyDemoFileTest): what docs/PERFORMANCE.md
 * measures each point against. Deterministic: the same [kb] always gives the same text.
 */

/** Long notes from a lesson: headings, to-dos with styles and a tag, items with a link, lines of text. */
fun heavyProse(kb: Int): String = buildString {
    var i = 0
    while (length < kb * 1024) {
        i++
        when {
            i % 40 == 0 -> append("## Sezione $i\n")
            i % 9 == 0 -> append("- [ ] controllare il punto $i con **attenzione** e *calma* #studio\n")
            i % 7 == 0 -> append("- voce dell'elenco numero $i, con un [link](https://example.org/p/$i) dentro\n")
            else -> append("Questa è la riga $i di una nota lunga, scritta come appunti di una lezione qualunque.\n")
        }
    }
}

/** Notes from a maths lesson: a $$ block every five lines, two inline formulas in the others. */
fun heavyMath(kb: Int): String = buildString {
    var i = 0
    while (length < kb * 1024) {
        i++
        when {
            i % 40 == 0 -> append("## Teorema $i\n")
            i % 5 == 0 -> append("\$\$\n\\int_0^{\\infty} e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2} + \\sum_{k=1}^{n} a_k x^k\n\$\$\n")
            else -> append("Sia \$x_$i \\in \\mathbb{R}\$ tale che \$f(x_$i) = \\frac{a}{b}\$, allora vale la tesi per ogni caso.\n")
        }
    }
}

/** A note of about 1 KB, the [n]th of a space: a few lines, to-dos, a tag, sometimes a link or a formula. */
fun ordinaryNote(n: Int): String = buildString {
    append("Appunti del giorno $n, da rileggere prima della prossima lezione.\n\n")
    var i = 0
    while (length < 1024) {
        i++
        when ((n + i) % 6) {
            0 -> append("- [ ] ripassare il capitolo ${n + i} #ripasso\n")
            1 -> append("- [x] scritto il riassunto della parte ${n + i}\n")
            2 -> append("Una riga con **grassetto**, *corsivo* e un [link](https://example.org/n/$n) per vedere la card.\n")
            3 -> append("La formula \$a^2 + b^2 = c^2\$ torna anche qui, nella riga ${n + i}.\n")
            4 -> append("1. primo passo della lista $i\n")
            else -> append("Testo semplice della nota $n, riga $i, senza niente di speciale dentro.\n")
        }
    }
}
