package me.pallino.ui.notes

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.times
import com.hrm.latex.renderer.measure.LatexMeasurerState
import com.hrm.latex.renderer.measure.rememberLatexMeasurer
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import me.pallino.data.orNullLogged

/** The annotation on a formula in [markdownText]: its LaTeX, which is also the id of what draws it. */
internal const val FORMULA_TAG = "formula"

/** KaTeX's letters look smaller than the same size in a text's typeface. */
private const val FORMULA_SCALE = 1.1f

/** Without this the library lays a formula out as a block of its own, with big operators and limits above them. */
private const val IN_A_LINE = "\\textstyle "

/** More than any formula worth writing: [formulaFits]. */
private const val MAX_FORMULA_LENGTH = 4000
private const val MAX_FORMULA_DEPTH = 100
private const val MAX_FORMULA_COMMANDS = 500

/** In pixels: both sides below 8191 always fit Compose's Constraints, which throw on what they can't hold. */
private const val MAX_FORMULA_SIZE = 8000f

/**
 * Whether the library can take [latex]. It reads a formula by recursion, also while it draws it, in the composition,
 * where nothing can catch a stack overflow: without this limit a note with thousands of "{" would stop the app each
 * time its card shows. Commands count as a whole because "\\sqrt\\sqrt\\sqrt" nests without any brace.
 */
internal fun formulaFits(latex: String): Boolean {
    if (latex.length > MAX_FORMULA_LENGTH) return false
    var depth = 0
    var commands = 0
    for (c in latex) {
        when (c) {
            '{' -> if (++depth > MAX_FORMULA_DEPTH) return false
            '}' -> depth--
            '\\' -> if (++commands > MAX_FORMULA_COMMANDS) return false
        }
    }
    return true
}

/**
 * The measurer of a screen's formulas ([ProvideFormulaMeasurer]): one parser and one cache for all of them, so a
 * formula written on many lines is measured once, and what was measured stays while the screen does.
 */
private val LocalFormulaMeasurer = staticCompositionLocalOf<LatexMeasurerState?> { null }

/**
 * One measurer for the formulas in [content] (a note's page, the grid of cards). The KaTeX fonts come a moment after
 * the first formula, from the library, which gives no way to have them before: then this measurer is made again and
 * the formulas in sight are measured again, once.
 */
@Composable
internal fun ProvideFormulaMeasurer(content: @Composable () -> Unit) {
    val measurer = rememberLatexMeasurer()
    CompositionLocalProvider(LocalFormulaMeasurer provides measurer, content = content)
}

/**
 * Starts loading the KaTeX fonts, which the library does once per process, in the background, the first time a
 * measurer is made: called where the app starts, they are there by the time a note with formulas opens.
 */
@Composable
internal fun StartFormulaFonts() {
    rememberLatexMeasurer()
}

/**
 * What draws each of [formulas], by its LaTeX; one that can't be drawn isn't in the map, so what is written stays. All
 * goes through the measurer, which does it here and now, and not through the library's `Latex`, which parses in a
 * coroutine of its own, where a failure can't be seen: [runCatching] also gets the errors its handlers (for an
 * Exception) don't. Short as it may be, one can still measure more than a layout can hold, and it stays as written too.
 */
@Composable
internal fun rememberFormulas(formulas: List<String>, color: Color, size: TextUnit, inLine: Boolean): Map<String, InlineTextContent> {
    val config = remember(color, size) {
        LatexConfig(fontSize = size * FORMULA_SCALE, theme = LatexTheme.light(color, Color.Transparent), accessibilityEnabled = true)
    }
    // the screen's measurer, or one of its own where there is none; the config goes with each formula
    val shared = LocalFormulaMeasurer.current
    val measurer = if (shared != null) shared else rememberLatexMeasurer(config)
    // the colour is fixed: this only spares the measurer a second go in a dark system
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current
    return remember(formulas, measurer, dark, density) {
        formulas.filter(::formulaFits).mapNotNull { latex ->
            runCatching { measurer.inlineContent((if (inLine) IN_A_LINE else "") + latex, config, dark) }.orNullLogged("measuring a formula")
                ?.takeIf { with(density) { maxOf(it.placeholder.width.toPx(), it.placeholder.height.toPx()) } <= MAX_FORMULA_SIZE }
                ?.let { latex to it }
        }.toMap()
    }
}

/**
 * [text], a line of a note from [markdownText], with its formulas drawn in it. They follow its [color] and its size;
 * one that can't be drawn shows as it is written.
 */
@Composable
internal fun NoteLine(
    text: AnnotatedString,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontSize: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val formulas = remember(text) { text.getStringAnnotations(FORMULA_TAG, 0, text.length).map { it.item }.distinct() }
    val drawn = if (formulas.isEmpty()) emptyMap() else rememberFormulas(formulas, color, if (fontSize.isSpecified) fontSize else style.fontSize, inLine = true)
    Text(
        text, modifier, color, style = style, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight,
        textDecoration = textDecoration, textAlign = textAlign, maxLines = maxLines, overflow = overflow, inlineContent = drawn,
        onTextLayout = onTextLayout,
    )
}

/** A formula on a card, small, cut at the card's side; [written] is what shows if it can't be drawn. */
@Composable
internal fun CardFormula(latex: String, color: Color, size: TextUnit, written: @Composable () -> Unit) {
    val formula = rememberFormulas(listOf(latex), color, size, inLine = false)[latex]
    if (formula == null) {
        written()
        return
    }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true)) { formula.children(latex) }
    }
}

/**
 * The formulas of a note being written, which draws them over its text: each measured once, when it is asked for
 * (a few at a time, the ones in sight first), then kept. In [color], at [size] as the preview has them.
 */
internal class FormulaBook(
    private val measurer: LatexMeasurerState,
    private val config: LatexConfig,
    private val dark: Boolean,
    private val density: Density,
) {
    /** A formula's size and baseline, in pixels. */
    class Size(val width: Float, val height: Float, val baseline: Float)

    private val sizes = HashMap<String, Size?>()
    private val drawn = HashMap<String, InlineTextContent?>()

    private fun key(latex: String, inLine: Boolean) = (if (inLine) IN_A_LINE else "") + latex.trim()

    /** Whether [latex] was measured already (it may not be drawable). */
    fun measured(latex: String, inLine: Boolean): Boolean = key(latex, inLine) in sizes

    /** [latex]'s size, measured now if it wasn't; null when it can't be drawn (too big, not LaTeX the library reads). */
    fun size(latex: String, inLine: Boolean): Size? = sizes.getOrPut(key(latex, inLine)) {
        if (!formulaFits(latex)) return@getOrPut null
        runCatching { measurer.measure(key(latex, inLine), config, dark) }.orNullLogged("measuring a formula")
            ?.takeIf { maxOf(it.widthPx, it.heightPx) in 0.5f..MAX_FORMULA_SIZE }
            ?.let { Size(it.widthPx, it.heightPx, it.baselinePx) }
    }

    /** What draws [latex], once it was measured and can be drawn. */
    fun content(latex: String, inLine: Boolean): InlineTextContent? {
        val k = key(latex, inLine)
        if (sizes[k] == null) return null
        return drawn.getOrPut(k) { runCatching { measurer.inlineContent(k, config, dark) }.orNullLogged("drawing a formula") }
    }

    /** [latex] drawn, at the size it was measured at: what [content] gives draws itself in that room. */
    @Composable
    fun Draw(latex: String, inLine: Boolean) {
        val c = content(latex, inLine) ?: return
        val s = sizes[key(latex, inLine)] ?: return
        Box(Modifier.size(with(density) { s.width.toDp() }, with(density) { s.height.toDp() })) { c.children(key(latex, inLine)) }
    }
}

/** A [FormulaBook] for formulas in [color] at [size], the screen's measurer's if there is one. */
@Composable
internal fun rememberFormulaBook(color: Color, size: TextUnit): FormulaBook {
    val config = remember(color, size) {
        LatexConfig(fontSize = size * FORMULA_SCALE, theme = LatexTheme.light(color, Color.Transparent), accessibilityEnabled = true)
    }
    val shared = LocalFormulaMeasurer.current
    val measurer = shared ?: rememberLatexMeasurer(config)
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current
    return remember(measurer, config, dark, density) { FormulaBook(measurer, config, dark, density) }
}
