package me.pallino.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import me.pallino.logic.SpeechChoice
import me.pallino.logic.appendSpoken
import me.pallino.logic.dictationLanguage
import me.pallino.logic.dictationLanguages
import me.pallino.logic.speechChoices
import me.pallino.logic.speechLanguageName
import java.util.Locale

/** The phone's languages (Android settings → Languages), in its order. */
fun phoneLocales(): List<Locale> = LocaleListCompat.getDefault().let { l -> (0 until l.size()).mapNotNull { l[it] } }

/**
 * Speech to text with Android's recognizer, on the phone when the language is downloaded (otherwise Google's speech
 * service does it; Pallino itself has no network access). A dictation goes on until [finish] or [cancel]: the
 * recognizer stops at each pause, and a new session starts. What is heard so far, the part still being recognised
 * included, comes to [onText]; when the dictation is over, the whole of it comes to [onDone], or why nothing could
 * be heard to [onFailed]. Use from the main thread.
 *
 * The language is the one picked in Profile ([picked]), asked for in a region and a way (on the phone, or online) the
 * recognizer has: what it says it has (Android 13+), else what usually works, tried in turn until one does. Left to
 * itself the recognizer took the phone's language, and a phone in "English (Italy)" (en-IT, which has no speech
 * model) or without the offline copy of its language got "language not supported".
 */
class VoiceInput(
    private val context: Context,
    /** The dictation language picked in Profile ("en", "it"), or "" for the phone's: read as each dictation starts. */
    private val picked: () -> String,
    private val onText: (String) -> Unit,
    private val onDone: (String) -> Unit,
    private val onFailed: (String) -> Unit,
    /** How loud one speaks, from 0 to 1. */
    private val onLoud: (Float) -> Unit = {},
) {
    private enum class State { Idle, Listening, Finishing }

    private var state = State.Idle
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var heard = ""
    /** Sessions in a row that heard nothing: after a few, it stops instead of beeping on forever. */
    private var quiet = 0

    private val phone = phoneLocales()
    /** Every dictation language, with the ways to ask for it: the phone's, English and Italian. */
    private val locales = phone + dictationLanguages(phone).filter { l -> phone.none { it.language == l } }.map(Locale::forLanguageTag)
    private var choices: List<SpeechChoice> = speechChoices(locales)
    /** What worked for each language, so the next dictation starts with it. */
    private val working = mutableMapOf<String, SpeechChoice>()
    /** The ways this dictation tries its language, fixed as it starts, and which one it is on. */
    private var plan: List<SpeechChoice> = emptyList()
    private var attempt = 0
    /** The session asked for is ready (onReadyForSpeech); before that, a "client" or "busy" error may be the last one's. */
    private var ready = false
    private var retries = 0

    /** The language this dictation is in. */
    private var language = ""

    init {
        askWhatItHas()
    }

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        recognizer?.cancel()
        heard = ""
        quiet = 0
        language = dictationLanguage(picked(), phone)
        plan = ways()
        attempt = 0
        retries = 0
        state = State.Listening
        listen()
    }

    /** A new recognizer: the last session's late callbacks don't reach the next one. */
    private fun renew() {
        recognizer?.destroy()
        recognizer = null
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

    /** The ways to try the current language, best first: what worked before, then the rest. */
    private fun ways(): List<SpeechChoice> {
        val lang = language
        val all = choices.filter { it.language == lang }
        return listOfNotNull(working[lang]) + (all - setOfNotNull(working[lang]))
    }

    private fun current(): SpeechChoice? = plan.getOrNull(attempt)

    private fun intent(choice: SpeechChoice?) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .apply {
            if (choice != null) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, choice.tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, choice.tag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, choice.offline)
            }
        }

    private fun listen() {
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        ready = false
        r.startListening(intent(current()))
    }

    /** Android 13+: which languages the recognizer has on the phone and online, to ask only for those. */
    private fun askWhatItHas() {
        if (Build.VERSION.SDK_INT < 33 || !available()) return
        val probe = SpeechRecognizer.createSpeechRecognizer(context)
        runCatching {
            probe.checkRecognitionSupport(
                intent(null), ContextCompat.getMainExecutor(context),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(s: RecognitionSupport) {
                        val known = speechChoices(locales, s.installedOnDeviceLanguages, s.onlineLanguages)
                        // for the next dictation: the one going on keeps its plan
                        if (known.isNotEmpty()) choices = known
                        probe.destroy()
                    }

                    override fun onError(error: Int) = probe.destroy()
                },
            )
        }.onFailure { probe.destroy() }
    }

    /** The next session, a moment after the last one closed (some recognizers are still busy right away). */
    private fun listenAgain() = main.postDelayed({ if (state == State.Listening) listen() }, 150)

    private fun end() {
        state = State.Idle
        if (heard.isBlank()) onFailed("Didn’t catch that") else onDone(heard)
    }

    private fun Bundle.text(): String = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    /** The recognizer turned the language down (not there, or not on the phone). */
    private fun languageRefused(error: Int): Boolean {
        val language = Build.VERSION.SDK_INT >= 31 &&
            (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        // asked to stay on the phone without the language there, some recognizers answer with a network error
        val offlineMissing = current()?.offline == true &&
            (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER)
        return language || offlineMissing
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            ready = true
            retries = 0
            // this way works: the next dictation in this language starts with it
            current()?.let { working[language] = it }
        }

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
            val stuck = !ready && (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
            when {
                state == State.Idle -> Unit
                // not started yet, "client" or "busy": a fresh recognizer, a couple of times
                state == State.Listening && stuck && retries < 2 -> {
                    retries++
                    renew()
                    listenAgain()
                }
                // still not: maybe this way is what it doesn't like, as for a language turned down
                state == State.Listening && stuck && attempt + 1 < plan.size -> {
                    retries = 0
                    attempt++
                    renew()
                    listenAgain()
                }
                // the language turned down this way: the next way, if there is one
                state == State.Listening && languageRefused(error) && attempt + 1 < plan.size -> {
                    if (working[language] == current()) working.remove(language)
                    attempt++
                    listenAgain()
                }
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

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = onLoud(((rmsdB + 2) / 12).coerceIn(0f, 1f))
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun message(error: Int): String {
        val name = speechLanguageName(language)
        return when {
            error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Pallino needs the microphone: allow it in the phone’s settings"
            languageRefused(error) || (Build.VERSION.SDK_INT >= 31 && error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) ->
                "$name isn’t available for speech on this phone: pick another in Profile → Dictation"
            error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER ->
                "Speech needs a connection, or $name downloaded for offline use"
            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The microphone is busy: try again"
            error == SpeechRecognizer.ERROR_AUDIO -> "Couldn’t record"
            error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn’t catch that"
            else -> "Speech didn’t work (error $error)"
        }
    }
}
