package com.gabriele.pallino.ui.focus

import com.gabriele.pallino.data.TaskId

/**
 * Where the review of today is: the cards of this pass in order, the one showing, and those skipped to see again
 * once the others are through. Skipping changes nothing in the task; it only puts the card aside.
 */
internal data class ReviewQueue(
    val cards: List<TaskId>,
    val index: Int = 0,
    val skipped: List<TaskId> = emptyList(),
    /** Today's order when the review started: a card keeps its place in it ("Why it's #3") in every pass. */
    val order: List<TaskId> = cards,
    /** 1 for today's cards, then one more each time the skipped ones come back. */
    val pass: Int = 1,
) {
    val current: TaskId? get() = cards.getOrNull(index)
    val next: TaskId? get() = cards.getOrNull(index + 1)

    /** The card showing was decided (done, tomorrow, discarded): on to the next. */
    fun decided() = copy(index = index + 1)

    /** The card showing is put aside, to come back after the others. */
    fun skip() = current?.let { copy(index = index + 1, skipped = skipped + it) } ?: this

    /** A new pass over the skipped cards that are still to do ([isOpen]), in the same order. */
    fun backToSkipped(isOpen: (TaskId) -> Boolean) =
        copy(cards = skipped.filter(isOpen), index = 0, skipped = emptyList(), pass = pass + 1)

    /** The card's place in today's order, from 1. */
    fun rankOf(id: TaskId) = order.indexOf(id) + 1
}
