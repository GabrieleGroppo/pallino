package me.pallino.logic.pool

import me.pallino.data.Note
import me.pallino.data.Space
import me.pallino.data.Task

/** What the pool already has like the line being written. */
data class PoolFinding(
    val kind: Kind = Kind.Nothing,
    /** What is still to do first. */
    val tasks: List<Task> = emptyList(),
    val notes: List<Note> = emptyList(),
    /** The tags and the spaces whose name starts as the only word written: to open. */
    val tags: List<PoolTag> = emptyList(),
    val spaces: List<Space> = emptyList(),
    /** The words found, folded ([folded]): the rows mark them. */
    val words: List<String> = emptyList(),
) {
    enum class Kind {
        /** With all the words, where one is. */
        Here,
        /** None where one is, but elsewhere. */
        Elsewhere,
        /** None with all the words: the ones with most of them. */
        Near,
        Nothing,
    }
}
