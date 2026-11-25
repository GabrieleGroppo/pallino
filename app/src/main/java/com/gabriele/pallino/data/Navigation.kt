package com.gabriele.pallino.data

/** Stable keys for the app's primary destinations; presentation and routes stay in the UI layer. */
enum class NavDestination(val key: String, val label: String) {
    Add("add", "Add"), Focus("focus", "Focus"), Timeline("timeline", "Timeline"), Tasks("tasks", "Tasks"), Notes("notes", "Notes"),
    Search("search", "Search");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

const val MIN_NAV_DESTINATIONS = 3

/**
 * One immutable configuration, shared by every bottom bar. Hidden entries retain their order. With [searchOnTop] Search
 * is a bar at the top of Add instead of a tab (unless the bar would keep fewer than [MIN_NAV_DESTINATIONS] tabs).
 */
data class NavigationPreferences(
    val order: List<NavDestination> = NavDestination.entries.toList(),
    val hidden: Set<NavDestination> = emptySet(),
    val searchOnTop: Boolean = false,
) {
    /** Repairs old/incomplete settings and prevents hiding the route to creation and settings. */
    fun normalized(): NavigationPreferences {
        val complete = (order + NavDestination.entries).distinct()
        val hide = (hidden - NavDestination.Add).toMutableSet()
        complete.forEach { if (complete.size - hide.size < MIN_NAV_DESTINATIONS) hide.remove(it) }
        return copy(order = complete, hidden = hide.toSet())
    }

    val visible: List<NavDestination> get() = normalized().let { p ->
        val shown = p.order.filterNot { it in p.hidden }
        if (p.searchOnTop && NavDestination.Search in shown && shown.size > MIN_NAV_DESTINATIONS) shown - NavDestination.Search else shown
    }

    /** Search has left the bottom bar for the top of Add. */
    val searchMovedUp: Boolean get() = searchOnTop && NavDestination.Search !in visible

    fun canHide(destination: NavDestination): Boolean = destination != NavDestination.Add &&
        destination in visible && visible.size > MIN_NAV_DESTINATIONS

    fun showing(destination: NavDestination, show: Boolean): NavigationPreferences {
        val p = normalized()
        return if (show) p.copy(hidden = p.hidden - destination) else
            if (p.canHide(destination)) p.copy(hidden = p.hidden + destination) else p
    }

    fun move(destination: NavDestination, delta: Int): NavigationPreferences {
        val p = normalized()
        val from = p.order.indexOf(destination)
        val to = (from + delta).coerceIn(p.order.indices)
        if (from == to) return p
        return p.copy(order = p.order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun settings(): Map<String, String> = normalized().let { p -> mapOf(
        "navigationOrder" to p.order.joinToString(",") { it.key },
        "navigationHidden" to NavDestination.entries.filter { it in p.hidden }.joinToString(",") { it.key },
        "searchOnTop" to p.searchOnTop.toString(),
    ) }

    companion object {
        fun read(order: String?, hidden: String?, searchOnTop: String? = null) = NavigationPreferences(
            order.orEmpty().split(',').mapNotNull(NavDestination::of),
            hidden.orEmpty().split(',').mapNotNull(NavDestination::of).toSet(),
            searchOnTop == "true",
        ).normalized()
    }
}
