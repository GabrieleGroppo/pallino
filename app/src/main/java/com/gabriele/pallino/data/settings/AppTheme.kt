package com.gabriele.pallino.data.settings

/**
 * The app's theme, chosen in Profile: its neutral colours and its typefaces, in light and dark alike
 * ([com.gabriele.pallino.data.ThemeMode] says which). The UI draws each one (`ui/theme/Themes`). [key] is how it is
 * saved; one not known (from a newer version) reads as [Default]. [colour] is how much of the spaces' colours it shows.
 */
enum class AppTheme(val key: String, val colour: ColourMode = ColourMode.Low) {
    /** Paper and cocoa, from the brand's beige and brown; serif titles, Inter. */
    Pallino("pallino"),
    /** Paper and ink, almost black and white; everything in iA Writer Quattro. */
    Typewriter("typewriter"),
    /** The colours of the phone's wallpaper (Android 12 and later), with Pallino's typefaces. */
    MaterialYou("you"),
    /**
     * Pallino with every space's colour let loose: headers in it, notes, their cards and an open note on its tint (what
     * extra high colour was).
     */
    Fireworks("fireworks", ColourMode.Extra),
    /** Dracula's night of greys and purple, with its light twin Alucard; JetBrains Mono titles, Inter. */
    Dracula("dracula");

    companion object {
        val Default = Pallino

        /**
         * The theme saved as [key]; without one, Material You for who had turned its switch on before themes
         * ([materialYou], the setting "materialYou"), else [Default]. Pallino in extra high colour ([colour], the
         * setting "colour" of before) is Fireworks.
         */
        fun read(key: String?, materialYou: Boolean = false, colour: String? = null): AppTheme {
            val theme = entries.firstOrNull { it.key == key } ?: if (key == null && materialYou) MaterialYou else Default
            return if (theme == Pallino && ColourMode.read(colour) == ColourMode.Extra) Fireworks else theme
        }
    }
}
