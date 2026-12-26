package me.pallino.data.settings

/**
 * The app's theme, chosen in Profile: its neutral colours and its typefaces, in light and dark alike
 * ([me.pallino.data.ThemeMode] says which). The UI draws each one (`ui/theme/Themes`). [key] is how it is
 * saved; one not known (from a newer version, or gone, as Fireworks) reads as [Default].
 */
enum class AppTheme(val key: String) {
    /** Paper and cocoa, from the brand's beige and brown; serif titles, Inter. */
    Pallino("pallino"),
    /** Paper and ink, almost black and white; everything in iA Writer Quattro. */
    Typewriter("typewriter"),
    /** The colours of the phone's wallpaper (Android 12 and later), with Pallino's typefaces. */
    MaterialYou("you"),
    /** Dracula's night of greys and purple, with its light twin Alucard; JetBrains Mono titles, Inter. */
    Dracula("dracula");

    companion object {
        val Default = Pallino

        /**
         * The theme saved as [key]; without one, Material You for who had turned its switch on before themes
         * ([materialYou], the setting "materialYou"), else [Default].
         */
        fun read(key: String?, materialYou: Boolean = false): AppTheme =
            entries.firstOrNull { it.key == key } ?: if (key == null && materialYou) MaterialYou else Default
    }
}
