package com.gabriele.taskapp.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.gabriele.taskapp.logic.appendSpoken

/**
 * Speech to text with Android's recognizer, on the phone when the language is downloaded (otherwise Google's speech
 * service does it; Pallino itself has no network access). A dictation goes on until [finish] or [cancel]: the
 * recognizer stops at each pause, and a new session starts. What is heard so far, the part still being recognised
 * included, comes to [onText]; when the dictation is over, the whole of it comes to [onDone], or why nothing could
 * be heard to [onFailed]. Use from the main thread.
 */
class VoiceInput(
    private val context: Context,
    private val onText: (String) -> Unit,
    private val onDone: (String) -> Unit,
    private val onFailed: (String) -> Unit,
) {
    private enum class State { Idle, Listening, Finishing }

    private var state = State.Idle
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var heard = ""
    /** Sessions in a row that heard nothing: after a few, it stops instead of beeping on forever. */
    private var quiet = 0

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        recognizer?.cancel()
        heard = ""
        quiet = 0
        state = State.Listening
        listen()
    }

    /** Stops listening: the last words are still recognised, then the whole dictation goes to onDone. */
    fun finish() {
        if (state != State.Listening) return
        state = State.Finishing
        recognizer?.stopListening()
    }

    /** Stops and throws away what was heard. */
    fun cancel() {
        state = State.Idle
        heard = ""
        recognizer?.cancel()
    }

    fun destroy() {
        cancel()
        recognizer?.destroy()
        recognizer = null
    }

    private fun listen() {
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName),
        )
    }

    /** The next session, a moment after the last one closed (some recognizers are still busy right away). */
    private fun listenAgain() = main.postDelayed({ if (state == State.Listening) listen() }, 150)

    private fun end() {
        state = State.Idle
        if (heard.isBlank()) onFailed("Didn’t catch that") else onDone(heard)
    }

    private fun Bundle.text(): String = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private val listener = object : RecognitionListener {
        override fun onPartialResults(partial: Bundle) {
            if (state != State.Idle) onText(appendSpoken(heard, partial.text()))
        }

        override fun onResults(results: Bundle) {
            if (state == State.Idle) return
            val said = results.text()
            if (said.isNotBlank()) quiet = 0
            heard = appendSpoken(heard, said)
            onText(heard)
            // a pause ended the session: go on listening, unless the dictation is over
            if (state == State.Listening) listenAgain() else end()
        }

        override fun onError(error: Int) {
            when {
                state == State.Idle -> Unit
                state == State.Finishing -> end()
                // a pause with nothing said: listen again, a few times
                (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && ++quiet < 4 -> listenAgain()
                heard.isNotBlank() -> end()
                else -> {
                    state = State.Idle
                    onFailed(message(error))
                }
            }
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun message(error: Int): String = when {
        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Pallino needs the microphone: allow it in the phone’s settings"
        error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER ->
            "Speech needs a connection, or your language downloaded for offline use"
        Build.VERSION.SDK_INT >= 31 && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) ->
            "Your language isn’t available for speech on this phone"
        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The microphone is busy: try again"
        error == SpeechRecognizer.ERROR_AUDIO -> "Couldn’t record"
        error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn’t catch that"
        else -> "Speech didn’t work (error $error)"
    }
}
