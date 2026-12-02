package com.gabriele.pallino.ui.notes

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * The text fields of [content] with a keyboard that leaves what is written as it is while [plain] says so: code, a
 * formula, a diagram. No corrections, suggestions or grammar checks, no capital letter by itself. When [plain] changes
 * with a field being written in, the keyboard is asked again, so that it changes at once.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlainKeyboard(plain: Boolean, content: @Composable () -> Unit) {
    val plainNow by rememberUpdatedState(plain)
    // the view the keyboard writes in, while a field of [content] has it
    val writing = remember { arrayOfNulls<View>(1) }
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            writing[0] = next.view
            next.startInputMethod(
                object : PlatformTextInputMethodRequest {
                    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                        val connection = request.createInputConnection(outAttributes)
                        if (plainNow) outAttributes.inputType = plainInput(outAttributes.inputType)
                        return connection
                    }
                },
            )
        }
    }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(plain) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        val view = writing[0] ?: return@LaunchedEffect
        view.context.getSystemService(InputMethodManager::class.java)?.restartInput(view)
    }
    InterceptPlatformTextInput(interceptor, content)
}

/** A text's [type] for a keyboard that changes nothing: no suggestions, corrections or capitals. */
private fun plainInput(type: Int): Int =
    (type or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) and
        InputType.TYPE_TEXT_FLAG_AUTO_CORRECT.inv() and
        InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE.inv() and
        InputType.TYPE_TEXT_FLAG_CAP_SENTENCES.inv() and
        InputType.TYPE_TEXT_FLAG_CAP_WORDS.inv() and
        InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS.inv()
