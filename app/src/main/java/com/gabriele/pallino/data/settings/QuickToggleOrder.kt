package com.gabriele.pallino.data.settings

/**
 * A quick toggle on Add, above the navigation bar: Project, then one per shortcut that is typed. A list's Style went with
 * Add's List mode: an order saved with it ("style") is read without it.
 */
enum class QuickToggle(val key: String) {
    Project("project"), Date("date"), Priority("priority"), Reminder("reminder"), Deadline("deadline"),
    Duration("duration"), Tags("tags"), Person("person"), Place("place"), Repeat("repeat"), Todo("todo"), Template("template"),
    /** A note's: the text of a photo, written where the cursor is. */
    Photo("photo");

    companion object {
        /** The toggle saved as [key], or null for one this version doesn't know. */
        fun of(key: String): QuickToggle? = entries.firstOrNull { it.key == key.trim() }
    }
}

/**
 * The order of the quick toggles on Add, set in Profile: each mode shows the ones it has in this order, the first ones
 * in the row that is always there, the others under it.
 */
data class QuickToggleOrder(val order: List<QuickToggle> = QuickToggle.entries) {
    /** Every toggle once; one a saved order doesn't have (added since) goes after the others. */
    fun normalized(): QuickToggleOrder = copy(order = (order + QuickToggle.entries).distinct())

    /** [toggle] one place up ([delta] -1) or down (1); at either end it stays. */
    fun move(toggle: QuickToggle, delta: Int): QuickToggleOrder {
        val p = normalized()
        val from = p.order.indexOf(toggle)
        val to = (from + delta).coerceIn(p.order.indices)
        if (from == to) return p
        return p.copy(order = p.order.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** "project,date,…", as saved. */
    fun encode(): String = normalized().order.joinToString(",") { it.key }

    companion object {
        /** What [encode] wrote; unknown keys are left out, missing toggles added: the usual order when nothing is saved. */
        fun read(value: String?): QuickToggleOrder =
            QuickToggleOrder(value.orEmpty().split(',').mapNotNull(QuickToggle::of)).normalized()
    }
}
