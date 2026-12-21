package me.pallino.data.settings

/** The parts of Home, in the order it shows them. The user picks which ones are there ([AppSettings.homeSections]). */
enum class HomeSection(val key: String, val label: String, val detail: String) {
    Pallino("pallino", "Pallino", "How it feels about your day, and the review of today"),
    Focus("focus", "Focus", "What to do first, and why"),
    Overdue("overdue", "Overdue", "Open tasks whose day or deadline has gone"),
    Today("today", "Today", "What is due today"),
    Next("next", "Coming up", "The next six days"),
    Recent("recent", "Recent notes", "The notes you wrote last"),
    Unfinished("unfinished", "Notes to finish", "Notes with items still to tick");

    companion object {
        /** Pallino and Focus, a page of their own, are there to be added. */
        val Default: Set<HomeSection> = setOf(Overdue, Today, Next, Recent)

        /** As saved: the keys of those shown. */
        fun encode(shown: Set<HomeSection>): String = entries.filter { it in shown }.joinToString(",") { it.key }

        /** What [encode] wrote: none is a choice too; never chosen (null), the default ones. A key unknown here is left out. */
        fun read(saved: String?): Set<HomeSection> {
            if (saved == null) return Default
            val keys = saved.split(',').toSet()
            return entries.filterTo(LinkedHashSet()) { it.key in keys }
        }
    }
}
