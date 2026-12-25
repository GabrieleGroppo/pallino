package me.pallino.ui.pool

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.data.ai.AiExtraction
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Ink

/**
 * Rambler: one says all there is to do, and the tasks come as cards while they speak ([RamblerCard]), the last words under
 * them until they are read too. Once it is over they are looked at, one can be left out, sent to another space or opened to
 * change it ([RamblerCardSheet]), more can be said after them, and one tap adds them all: nothing is saved before. [onLeave]
 * adds none.
 */
@Composable
internal fun RamblerPage(voice: PoolVoice, spoken: Spoken?, state: PoolUiState, draft: CardDraft?, onAction: (PoolAction) -> Unit, onLeave: () -> Unit) {
    val open = draft?.let { d -> spoken?.cards?.firstOrNull { it.id == d.id } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().covered(open != null)) { Cards(voice, spoken, state.spaces, onAction, onLeave) }
        if (open != null) RamblerCardSheet(open, draft, state, onAction)
    }
}

@Composable
private fun Cards(voice: PoolVoice, spoken: Spoken?, spaces: List<Space>, onAction: (PoolAction) -> Unit, onLeave: () -> Unit) {
    val cards = spoken?.cards.orEmpty()
    val listens = voice.phase == PoolVoice.Phase.Listening
    val busy = voice.on || spoken?.reading == true
    // as it starts, before the first word: there is nothing to go back from
    val words = if (voice.on && spoken == null) voice.heard else spoken?.unread.orEmpty()
    // back, with something said: it is over, and there it is to look at. Only from there one leaves
    BackHandler { if (listens && spoken != null) voice.toggle() else onLeave() }
    KeepsAwake(voice.on)
    // a tap on the page isn't one on what is under it; not clickable, or all of it is read aloud as one button
    Column(Modifier.fillMaxSize().background(Ink.Backdrop).pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Rambler", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                Text(statusOf(voice, spoken), color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            LineButton(AppIcons.Close, "Close Rambler", filled = false, onClick = onLeave)
        }
        if (cards.isEmpty()) Said(words, busy, spoken, Modifier.weight(1f))
        else {
            val list = rememberLazyListState()
            // what comes is seen as it comes
            LaunchedEffect(cards.size, words, busy) { if (busy) list.animateScrollToItem(if (words.isEmpty()) cards.lastIndex else cards.size, scrollOffset = TO_THE_END) }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cards, key = { it.id }) { card ->
                    RamblerCard(
                        card, spaces, Modifier.animateItem(),
                        // one can't write and speak at once: what was said so far is read meanwhile, and more can be said after
                        onOpen = { if (listens) voice.toggle(); onAction(PoolAction.SpokenOpened(card.id)) },
                        onSpace = { onAction(PoolAction.SpokenSpacePicked(card.id, it)) }, onLeaveOut = { onAction(PoolAction.SpokenDropped(card.id)) },
                    )
                }
                if (busy && words.isNotEmpty()) item("words") { Text(words, color = Ink.Muted, fontSize = 18.sp, lineHeight = 26.sp, modifier = Modifier.animateItem().padding(horizontal = 6.dp, vertical = 4.dp)) }
                if (!busy) spoken?.let(::howRead)?.let { item("how") { Text(it, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 6.dp)) } }
            }
        }
        if (busy) Listening(voice, large = cards.isEmpty())
        else Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cards.isEmpty()) BigButton("Say more", Modifier.weight(1f), onClick = voice::toggle)
            else {
                Chip("Say more", voice::toggle, background = Ink.Line) { Icon(AppIcons.Rambler, null, tint = Ink.Text, modifier = Modifier.size(20.dp)) }
                BigButton("Add " + tasksSaid(cards.size), Modifier.weight(1f)) { onAction(PoolAction.SpokenAdded) }
            }
        }
    }
}

/** What one is here to do next. */
@Composable
private fun BigButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 52.dp).widthIn(min = 124.dp).clip(CircleShape).background(Ink.Accent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center,
) { Text(label, color = Ink.OnAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }

/** The words alone, large: what to do before there are any, and what was heard while no task is made of it. */
@Composable
private fun Said(words: String, busy: Boolean, spoken: Spoken?, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (busy) {
            val said = words.ifEmpty { spoken?.said.orEmpty() }
            Text(said.ifEmpty { "Say all you have to do" }, color = if (said.isEmpty()) Ink.Muted else Ink.Text, fontSize = 26.sp, lineHeight = 36.sp)
            if (said.isEmpty()) Text("One thing after the other, as it comes: when, by when, how urgent. The tasks are made while you speak.", color = Ink.Muted, fontSize = 16.sp, lineHeight = 23.sp)
        } else if (spoken != null) {
            Text("“${spoken.said}”", color = Ink.Muted, fontSize = 18.sp, lineHeight = 26.sp)
            howRead(spoken)?.let { Text(it, color = Ink.Muted, fontSize = 14.sp) }
        }
    }
}

/** The dots, as loud as one speaks, and the button that ends it. */
@Composable
private fun Listening(voice: PoolVoice, large: Boolean) {
    val listens = voice.phase == PoolVoice.Phase.Listening
    // a phone on its side has little room, and it is for the tasks
    val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    val height by animateDpAsState(if (short) 56.dp else if (large) 210.dp else 120.dp, label = "dots")
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        // the wider, the bigger the dots, and the fewer of them one over the other
        VoiceDots(Ink.Accent, { if (listens) voice.loud else 0f }, Modifier.widthIn(max = if (short) 190.dp else 420.dp).fillMaxWidth().height(height))
    }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = if (short) 4.dp else 20.dp).heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
        if (listens) BigButton("Done", onClick = voice::toggle)
    }
}

/** One can think between a task and the other: the screen doesn't go off meanwhile. */
@Composable
private fun KeepsAwake(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Further than anything is tall, in pixels: a list stops at its end. */
private const val TO_THE_END = 10_000

private fun statusOf(voice: PoolVoice, spoken: Spoken?): String {
    val count = spoken?.cards.orEmpty().size
    return when {
        voice.phase == PoolVoice.Phase.Listening -> if (count == 0) "Listening" else "Listening · " + tasksSaid(count)
        voice.on || spoken?.reading == true -> if (spoken?.inCloud == true) "Asking the AI…" else "Finding the tasks…"
        count == 0 -> "No task in there"
        else -> tasksSaid(count) + " to add"
    }
}

/** Why the AI didn't read it, if it didn't. */
private fun howRead(spoken: Spoken): String? = when (spoken.problem) {
    null -> if (spoken.byAi) null else "Read without AI: say “then” between a task and the next. The AI, in Profile, does without, and finds the space too."
    AiExtraction.KeyMissing, AiExtraction.KeyRejected -> "Read without AI: check your key in Profile → AI."
    AiExtraction.NoCredit, AiExtraction.RateLimited -> "Read without AI: your key has no requests left for now."
    AiExtraction.Offline -> "Read without AI: it can’t be reached now."
    else -> "Read without AI: it couldn’t read this."
}
