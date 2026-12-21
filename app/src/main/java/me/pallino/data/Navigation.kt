package me.pallino.data

/** The places the bottom bar can have, by stable keys; presentation and routes stay in the UI layer. */
enum class NavDestination(val key: String, val label: String) {
    Home("home", "Home"), Timeline("timeline", "Timeline"), Tasks("tasks", "Tasks"), Notes("notes", "Notes"), Search("search", "Search"),
    Focus("focus", "Focus"), Spaces("spaces", "Spaces"), Profile("profile", "Profile");

    companion object {
        /** The place saved as [key], or null for one this version doesn't have. */
        fun of(key: String) = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

/**
 * The places pinned in the bottom bar, from the left: one immutable configuration, shared by every bar. From [MIN_PINS]
 * to [MAX_PINS] of them; the others are still a path away.
 */
data class NavigationPreferences(val pins: List<NavDestination> = DefaultPins) {
    /** Repairs damaged settings: each place once, no more than fit, and never an empty bar. */
    fun normalized(): NavigationPreferences {
        val kept = pins.distinct().take(MAX_PINS)
        return copy(pins = if (kept.size >= MIN_PINS) kept else (kept + DefaultPins).distinct().take(MIN_PINS))
    }

    val visible: List<NavDestination> get() = normalized().pins

    /** Where the app opens and where Back ends: the first place of the bar to stay on, which Search and Profile aren't. */
    val first: NavDestination get() = visible.firstOrNull { it != NavDestination.Search && it != NavDestination.Profile } ?: NavDestination.Home

    /** Whether [destination] can be pinned, or taken off: the bar has room, or enough left. */
    fun canChange(destination: NavDestination): Boolean = visible.let { if (destination in it) it.size > MIN_PINS else it.size < MAX_PINS }

    fun pinning(destination: NavDestination, pinned: Boolean): NavigationPreferences {
        val now = normalized()
        if (pinned == destination in now.pins || !canChange(destination)) return now
        return now.copy(pins = if (pinned) now.pins + destination else now.pins - destination)
    }

    fun move(destination: NavDestination, delta: Int): NavigationPreferences {
        val now = normalized()
        val from = now.pins.indexOf(destination)
        if (from < 0) return now
        val to = (from + delta).coerceIn(now.pins.indices)
        return if (from == to) now else now.copy(pins = now.pins.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun settings(): Map<String, String> = mapOf("navigationPins" to visible.joinToString(",") { it.key })

    companion object {
        const val MIN_PINS = 2
        const val MAX_PINS = 5

        private val DefaultPins =
            listOf(NavDestination.Home, NavDestination.Timeline, NavDestination.Tasks, NavDestination.Notes, NavDestination.Search)

        /** The tabs up to 0.29, when Search was always after them and Home wasn't there. */
        private val OldTabs = listOf(NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks, NavDestination.Notes)

        /**
         * The [pins] saved; before there were any, from the [order] of the tabs and the ones [hidden]: Home takes the place
         * of Focus, which is part of it, first, and Search stays last.
         */
        fun read(pins: String?, order: String?, hidden: String?): NavigationPreferences {
            fun places(keys: String?) = keys.orEmpty().split(',').mapNotNull(NavDestination::of)
            if (pins != null) return NavigationPreferences(places(pins)).normalized()
            val tabs = (places(order).filter { it in OldTabs } + OldTabs).distinct() - places(hidden).toSet() - NavDestination.Focus
            return NavigationPreferences(listOf(NavDestination.Home) + tabs + NavDestination.Search).normalized()
        }
    }
}
