package com.gabriele.pallino.data

/** Stable keys for the tabs of the bottom bar; presentation and routes stay in the UI layer. */
enum class NavDestination(val key: String, val label: String) {
    Focus("focus", "Focus"), Timeline("timeline", "Timeline"), Tasks("tasks", "Tasks"), Notes("notes", "Notes");

    companion object {
        /** The tab saved as [key], or null for one this version doesn't have (Add and Search were tabs once). */
        fun of(key: String) = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

/**
 * One immutable configuration, shared by every bottom bar. Focus and Timeline can be hidden, and retain their place;
 * Tasks and Notes are always there.
 */
data class NavigationPreferences(
    val order: List<NavDestination> = NavDestination.entries.toList(),
    val hidden: Set<NavDestination> = emptySet(),
) {
    /** Repairs old or incomplete settings. */
    fun normalized(): NavigationPreferences =
        copy(order = (order + NavDestination.entries).distinct(), hidden = hidden.filter(::canHide).toSet())

    val visible: List<NavDestination> get() = normalized().let { p -> p.order.filterNot { it in p.hidden } }

    fun canHide(destination: NavDestination): Boolean = destination == NavDestination.Focus || destination == NavDestination.Timeline

    fun showing(destination: NavDestination, show: Boolean): NavigationPreferences {
        val p = normalized()
        return p.copy(hidden = if (show) p.hidden - destination else p.hidden + destination).normalized()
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
    ) }

    companion object {
        fun read(order: String?, hidden: String?) = NavigationPreferences(
            order.orEmpty().split(',').mapNotNull(NavDestination::of),
            hidden.orEmpty().split(',').mapNotNull(NavDestination::of).toSet(),
        ).normalized()
    }
}
