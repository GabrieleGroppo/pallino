package com.gabriele.pallino.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A message for the toast; [action] is the label of its button ("Undo", "Open"), if it has one. */
data class UserMessage(val id: Long, val text: String, val action: String? = null)

/**
 * The app's messages, one at a time: ViewModels post them, the root of the UI shows them (with the toast) and says
 * so with [shown]. What a message's button does is kept here, not in the state, and runs in the app's [scope], so a
 * message about something just left (a note deleted, then Back) still has its Undo.
 */
class Messages(private val scope: CoroutineScope) {
    private val _current = MutableStateFlow<UserMessage?>(null)
    val current: StateFlow<UserMessage?> = _current
    private val actions = LinkedHashMap<Long, suspend () -> Unit>()
    private var next = 0L

    fun show(text: String, action: String? = null, onAction: (suspend () -> Unit)? = null) {
        val id = next++
        if (action != null && onAction != null) {
            actions[id] = onAction
            // the toast of an older one is long gone
            while (actions.size > MAX_KEPT) actions.remove(actions.keys.first())
        }
        _current.value = UserMessage(id, text, action?.takeIf { onAction != null })
    }

    fun shown(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }

    /** The button of message [id] was tapped. */
    fun act(id: Long) {
        actions.remove(id)?.let { action -> scope.launch { action() } }
    }

    private companion object {
        const val MAX_KEPT = 10
    }
}

/**
 * The app's [Messages], for a composable deep down that has something to say (a link no app opens): the same toast as
 * the rest, not the system's. Null where none is provided (a screen on its own in a test); nothing is shown then.
 */
val LocalMessages = staticCompositionLocalOf<Messages?> { null }
