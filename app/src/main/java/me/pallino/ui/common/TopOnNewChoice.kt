package me.pallino.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * A list starts from the top when another space or project is opened, as on the web: [toTop] runs when [shown]
 * changes, not when the list comes back (from a task, a note).
 */
@Composable
fun TopOnNewChoice(shown: Any?, toTop: suspend () -> Unit) {
    var last by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (shown != last) {
            last = shown
            toTop()
        }
    }
}
