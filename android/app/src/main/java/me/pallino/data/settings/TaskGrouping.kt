package me.pallino.data.settings

/** What the list of every task is divided by. [key] is how it is saved. */
enum class TaskGrouping(val key: String) {
    Day("day"), Project("project"), Priority("priority"), Person("person");

    companion object {
        val Default = Day

        /** The one saved as [key]; never chosen, or one unknown here, the usual one. */
        fun read(key: String?): TaskGrouping = entries.firstOrNull { it.key == key } ?: Default
    }
}
