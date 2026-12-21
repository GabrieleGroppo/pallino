package me.pallino.data.settings

/** The parts of Home. The user picks which ones are there, and in what order ([AppSettings.homeSections]). */
enum class HomeSection(val key: String, val label: String, val detail: String) {
    Pallino("pallino", "Pallino", "Its mood, and the review of today"),
    Shortcuts("shortcuts", "Shortcuts", "What you open often"),
    Focus("focus", "Focus", "What to do first, and why"),
    Overdue("overdue", "Overdue", "Their day or deadline has gone"),
    Today("today", "Today", "What is due today"),
    Next("next", "Coming up", "The next six days"),
    Recent("recent", "Recent notes", "The notes you wrote last"),
    Unfinished("unfinished", "Notes to finish", "Notes with items still to tick");

    companion object {
        /** Pallino and Focus, a page of their own, are there to be added. */
        val Default: List<HomeSection> = listOf(Shortcuts, Overdue, Today, Next, Recent)

        /** As saved: the keys of those shown, in their order. */
        fun encode(shown: List<HomeSection>): String = shown.joinToString(",") { it.key }

        /** What [encode] wrote: none is a choice too; never chosen (null), the default ones. A key unknown here is left out. */
        fun read(saved: String?): List<HomeSection> {
            if (saved == null) return Default
            return saved.split(',').mapNotNull { key -> entries.firstOrNull { it.key == key } }.distinct()
        }
    }
}

/** With [section] shown too: after the ones that come before it when nothing is moved, so that taken off and put back it is where it was. */
fun List<HomeSection>.showing(section: HomeSection): List<HomeSection> =
    if (section in this) this else toMutableList().apply { add(indexOfLast { it < section } + 1, section) }
