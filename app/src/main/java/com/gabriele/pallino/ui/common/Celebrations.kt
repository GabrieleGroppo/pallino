package com.gabriele.pallino.ui.common

import com.gabriele.pallino.data.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Clock
import java.time.LocalDateTime

/** A task just done, to celebrate: confetti, or with [rockets] Pallino shooting down the tasks escaping its head. */
data class Celebration(val id: Long, val rockets: Boolean)

/**
 * The celebrations of the tasks the user ticks, one per tick: ViewModels post them with [taskDone], the root of the UI
 * plays them and says so with [shown]. An important task (priority [ROCKETS_UP_TO] or higher) gets Pallino's rockets,
 * any other the confetti. [lastDone] is when the last task was done, for Pallino's mood.
 */
class Celebrations(private val clock: Clock = Clock.systemDefaultZone()) {
    private val _current = MutableStateFlow<Celebration?>(null)
    val current: StateFlow<Celebration?> = _current
    private val _lastDone = MutableStateFlow<LocalDateTime?>(null)
    val lastDone: StateFlow<LocalDateTime?> = _lastDone
    private var next = 0L

    /** The user has just done [task] (a habit's day too); unticking one, or undoing, is no reason to celebrate. */
    fun taskDone(task: Task) {
        _lastDone.value = LocalDateTime.now(clock)
        _current.value = Celebration(next++, rockets = task.prio <= ROCKETS_UP_TO)
    }

    fun shown(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }

    companion object {
        /** Urgent (1) and high (2) priority tasks get the rockets. */
        const val ROCKETS_UP_TO = 2
    }
}
