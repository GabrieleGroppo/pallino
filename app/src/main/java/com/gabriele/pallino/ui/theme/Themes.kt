package com.gabriele.pallino.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.gabriele.pallino.data.settings.AppTheme

/**
 * A theme's neutral colours in one of light and dark: what [Ink] gives when Material You doesn't. Text, muted and faint
 * stay at 4.5:1 or more on [surface] and [chip]; [outline] at 3:1 (checked in AppearanceTest for every theme).
 */
data class Neutrals(
    val surface: Color,
    val elevated: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val chip: Color,
    val outline: Color,
    val handle: Color,
    val neutralContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val backdrop: Color,
    val toast: Color,
    val danger: Color,
)

/**
 * Everything a theme decides, as values: its neutrals in [light] and [dark], the charcoal [neutralHeader] of Focus,
 * Profile and "all spaces" (white on it), its typefaces, its name in Profile and what its preview shows besides the
 * neutrals ([previewChip], [previewAccent], [previewHeader]: null for the neutrals' own). Screens read these values,
 * never which theme it is; a new theme is one more [ThemeStyle].
 */
data class ThemeStyle(
    val label: String,
    val light: Neutrals,
    val dark: Neutrals,
    val neutralHeader: Color,
    val uiFamily: FontFamily,
    val displayFamily: FontFamily,
    val noteFamily: FontFamily,
    val previewChip: Color? = null,
    val previewAccent: Color? = null,
    val previewHeader: Color? = null,
)

private val Cocoa = Color(0xFF2B2019)

/** The theme's values: the one place that tells the themes apart. */
val AppTheme.style: ThemeStyle
    get() = when (this) {
        AppTheme.Pallino -> PallinoStyle
        AppTheme.Typewriter -> TypewriterStyle
        AppTheme.MaterialYou -> MaterialYouStyle
        AppTheme.Fireworks -> FireworksStyle
        AppTheme.Dracula -> DraculaStyle
    }

/** The header of Focus, Profile and "all spaces" in the theme, with white on it in both light and dark. */
val AppTheme.neutralHeader: Color get() = style.neutralHeader

/** The theme's neutrals, light or [dark]. Material You falls back on Pallino's where the phone has no wallpaper colours. */
fun AppTheme.neutrals(dark: Boolean): Neutrals = style.let { if (dark) it.dark else it.light }

private val PallinoLight = Neutrals(
    surface = Color(0xFFFFFCF8), elevated = Color.White, text = Color(0xFF221A13), muted = Color(0xFF584C41),
    faint = Color(0xFF74685C), line = Color(0xFFEFE8DF), chip = Color(0xFFF3EDE5), outline = Color(0xFF93877B),
    handle = Color(0xFFD3C8BB), neutralContainer = Color(0xFFEDE4D8), accent = Color(0xFF2B2019), onAccent = Color.White,
    backdrop = Color(0xFFF4EEE6), toast = Color(0xFF1E1712), danger = Color(0xFFB3261E),
)

private val PallinoDark = Neutrals(
    surface = Color(0xFF16120F), elevated = Color(0xFF241E19), text = Color(0xFFF4EDE5), muted = Color(0xFFC4B8AB),
    faint = Color(0xFF9A8D80), line = Color(0xFF2E2620), chip = Color(0xFF2B241E), outline = Color(0xFF7E7266),
    handle = Color(0xFF4E443B), neutralContainer = Color(0xFF3A3129), accent = Color(0xFFE9D6BD), onAccent = Color(0xFF2B2019),
    backdrop = Color(0xFF110E0B), toast = Color(0xFF3D342C), danger = Color(0xFFFF8A80),
)

// paper and ink: no warmth and no tint, the page a little off white as a sheet of paper
private val TypewriterLight = Neutrals(
    surface = Color(0xFFFBFBF8), elevated = Color.White, text = Color(0xFF141414), muted = Color(0xFF474747),
    faint = Color(0xFF666666), line = Color(0xFFE7E7E2), chip = Color(0xFFF0F0EB), outline = Color(0xFF8A8A86),
    handle = Color(0xFFCFCFCA), neutralContainer = Color(0xFFE3E3DE), accent = Color(0xFF1B1B1B), onAccent = Color.White,
    backdrop = Color(0xFFF2F2EE), toast = Color(0xFF1B1B1B), danger = Color(0xFFB3261E),
)

private val TypewriterDark = Neutrals(
    surface = Color(0xFF121212), elevated = Color(0xFF1E1E1E), text = Color(0xFFEDEDEA), muted = Color(0xFFBDBDB9),
    faint = Color(0xFF8F8F8B), line = Color(0xFF2A2A2A), chip = Color(0xFF232323), outline = Color(0xFF777773),
    handle = Color(0xFF474745), neutralContainer = Color(0xFF333333), accent = Color(0xFFEDEDEA), onAccent = Color(0xFF141414),
    backdrop = Color(0xFF0C0C0C), toast = Color(0xFF333333), danger = Color(0xFFFF8A80),
)

// Dracula's palette (draculatheme.com; MIT, its notice in assets/licenses/themes): the background, the current line,
// its foreground, its comments' blue-grey and the purple, lightened or darkened only where a text has to reach its contrast
private val DraculaDark = Neutrals(
    surface = Color(0xFF282A36), elevated = Color(0xFF343746), text = Color(0xFFF8F8F2), muted = Color(0xFFC3C8E0),
    faint = Color(0xFF9AA4CC), line = Color(0xFF343746), chip = Color(0xFF383A4A), outline = Color(0xFF7A84AE),
    handle = Color(0xFF44475A), neutralContainer = Color(0xFF44475A), accent = Color(0xFFBD93F9), onAccent = Color(0xFF191A21),
    backdrop = Color(0xFF21222C), toast = Color(0xFF44475A), danger = Color(0xFFFF8F8F),
)

// Alucard, Dracula's light twin: its cream page and ink, with a deeper purple
private val DraculaLight = Neutrals(
    surface = Color(0xFFFFFBEB), elevated = Color.White, text = Color(0xFF1F1F1F), muted = Color(0xFF4F4A35),
    faint = Color(0xFF635D44), line = Color(0xFFEDE8D2), chip = Color(0xFFF2EED9), outline = Color(0xFF8C8670),
    handle = Color(0xFFCFCFDE), neutralContainer = Color(0xFFE6E2CC), accent = Color(0xFF5235B0), onAccent = Color.White,
    backdrop = Color(0xFFF5F0DA), toast = Color(0xFF2B2D3A), danger = Color(0xFFB3261E),
)

/** The app's own text (not notes) in the theme. */
val AppTheme.uiFamily: FontFamily get() = style.uiFamily

/** The big titles of the overviews and of the welcome screen in the theme. */
val AppTheme.displayFamily: FontFamily get() = style.displayFamily

/** Notes in the theme, unless another typeface is chosen for them. */
val AppTheme.noteFamily: FontFamily get() = style.noteFamily

/** The theme's name in Profile. */
val AppTheme.label: String get() = style.label

private val PallinoStyle = ThemeStyle(
    "Pallino", PallinoLight, PallinoDark, Cocoa, uiFamily = InterFamily, displayFamily = LiterataFamily, noteFamily = InterFamily,
)

private val TypewriterStyle = ThemeStyle(
    "Typewriter", TypewriterLight, TypewriterDark, Color(0xFF1B1B1B),
    uiFamily = QuattroFamily, displayFamily = QuattroFamily, noteFamily = QuattroFamily,
)

// the wallpaper's colours come in at run time (Appearance.wallpaper); without them, Pallino's
private val MaterialYouStyle = PallinoStyle.copy(label = "Material You")

// Pallino with the spaces' colours let loose (AppTheme.colour): a pink, a sunny chip and a blue header in its preview
private val FireworksStyle = PallinoStyle.copy(
    label = "Fireworks", previewChip = Color(0xFFFFD166), previewAccent = Color(0xFFEF476F), previewHeader = Color(0xFF118AB2),
)

// Dracula's current line behind its headers, a pink chip in its preview
private val DraculaStyle = ThemeStyle(
    "Dracula", DraculaLight, DraculaDark, Color(0xFF44475A),
    uiFamily = InterFamily, displayFamily = CodeFamily, noteFamily = InterFamily, previewChip = Color(0xFFFF79C6),
)

/** What a theme's preview in Profile is drawn with: its page, text, chip and main colour, light or [dark]. */
data class ThemePreview(val surface: Color, val text: Color, val chip: Color, val accent: Color, val header: Color)

/** [ThemePreview] of the theme, whichever is chosen now; Material You with the wallpaper's colours, if the phone has some. */
fun AppTheme.preview(dark: Boolean): ThemePreview {
    val you = Appearance.wallpaper?.takeIf { this == AppTheme.MaterialYou }?.let { if (dark) it.dark else it.light }
    if (you != null) return ThemePreview(you.surface, you.onSurface, you.surfaceContainerHigh, you.primary, Appearance.wallpaper!!.light.primary)
    val n = neutrals(dark)
    val st = style
    return ThemePreview(n.surface, n.text, st.previewChip ?: n.chip, st.previewAccent ?: n.accent, st.previewHeader ?: st.neutralHeader)
}
