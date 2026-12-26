package me.pallino.ui.pool

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import me.pallino.voice.VoiceInput
import kotlinx.coroutines.delay

/** Speaking instead of writing: a tap starts it, another ends it. */
@Stable
internal class PoolVoice {
    enum class Phase { Off, Listening, Finishing }

    var phase by mutableStateOf(Phase.Off)
        internal set
    /** What was heard so far. */
    var heard by mutableStateOf("")
        internal set
    /** How loud one speaks, from 0 to 1. */
    var loud by mutableFloatStateOf(0f)
        internal set
    internal var onTap: () -> Unit = {}
    internal var onCancel: () -> Unit = {}

    val on: Boolean get() = phase != Phase.Off

    /** Starts listening, or, listening already, ends: what was said comes once it has all been heard. */
    fun toggle() = onTap()

    /** Stops, and what was said is nothing. */
    fun cancel() = onCancel()
}

/** How long the last words can take to come, before what was heard so far is used. */
private const val LAST_WORDS_MS = 6000L

@Composable
internal fun rememberPoolVoice(
    language: String,
    /** What was heard so far, as it goes on. */
    onHearing: (String) -> Unit,
    onHeard: (String) -> Unit, onProblem: (String) -> Unit,
): PoolVoice {
    val context = LocalContext.current
    val voice = remember { PoolVoice() }
    val picked by rememberUpdatedState(language)
    val hearing by rememberUpdatedState(onHearing)
    val hear by rememberUpdatedState(onHeard)
    val problem by rememberUpdatedState(onProblem)
    val done = { said: String ->
        voice.phase = PoolVoice.Phase.Off
        if (said.isBlank()) problem("Didn’t catch that") else hear(said)
    }
    val input = remember {
        VoiceInput(
            context, { picked }, onText = { voice.heard = it; hearing(it) }, onDone = { done(it) },
            // stopped halfway, what it had heard is not lost
            onFailed = { if (voice.heard.isNotBlank()) done(voice.heard) else { voice.phase = PoolVoice.Phase.Off; problem(it) } }, onLoud = { voice.loud = it },
        )
    }
    fun start() {
        if (!input.available()) return problem("This phone has no speech recognition")
        voice.heard = ""
        voice.loud = 0f
        voice.phase = PoolVoice.Phase.Listening
        input.start()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else problem("Pallino needs the microphone to hear you")
    }
    voice.onTap = {
        when (voice.phase) {
            PoolVoice.Phase.Off -> if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start() else ask.launch(Manifest.permission.RECORD_AUDIO)
            PoolVoice.Phase.Listening -> { voice.phase = PoolVoice.Phase.Finishing; input.finish() }
            PoolVoice.Phase.Finishing -> Unit
        }
    }
    voice.onCancel = { input.cancel(); voice.phase = PoolVoice.Phase.Off }
    LaunchedEffect(voice.phase) {
        if (voice.phase == PoolVoice.Phase.Finishing) {
            delay(LAST_WORDS_MS)
            input.cancel()
            done(voice.heard)
        }
    }
    // gone while it listens (the phone turned on its side), what was said stays
    DisposableEffect(Unit) { onDispose { input.destroy(); if (voice.on && voice.heard.isNotBlank()) done(voice.heard) else voice.phase = PoolVoice.Phase.Off } }
    return voice
}
