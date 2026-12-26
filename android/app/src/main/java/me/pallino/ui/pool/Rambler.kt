package me.pallino.ui.pool

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.pallino.data.SpaceId
import me.pallino.data.ai.AiExtraction
import me.pallino.logic.pool.PoolTarget
import me.pallino.logic.pool.SpokenEdit
import me.pallino.logic.pool.SpokenTask
import me.pallino.logic.pool.SpokenTasks
import me.pallino.logic.pool.among
import me.pallino.logic.pool.and
import me.pallino.logic.pool.without

/**
 * A task heard, with what was changed in it by hand, and where it would go: the space understood, or picked on it. [who] it is
 * for, as that space calls them. [id] stays the same as the task is read again, with more said after it.
 */
data class SpokenCard(val task: SpokenTask, val target: PoolTarget, val who: String = "", val id: Int = 0)

/** What is being said and the tasks found in it, not added yet. */
data class Spoken(
    /** All that was said, and how much of it has been [read]: the [cards] are of that. */
    val said: String, val read: String = "", val cards: List<SpokenCard> = emptyList(),
    /** Being read, by the AI in the cloud ([inCloud]) or here. */
    val reading: Boolean = false, val inCloud: Boolean = false,
    /** Who read it: the AI or, with it off or with a [problem], the rules. */
    val byAi: Boolean = false, val problem: AiExtraction? = null,
) {
    /** The last words, of no card yet. */
    val unread: String get() = said.after(read)
}

/** What was said after [read]. Counted in words: the recognizer goes back on some of them, but hardly on how many they are. */
private fun String.after(read: String): String = if (read.isEmpty()) this else split(SPACES).drop(read.split(SPACES).size).joinToString(" ")

/** With [words], said after the microphone was turned on again: they are another sentence. */
private fun String.then(words: String): String = when {
    isBlank() || words.isBlank() -> this + words.trim()
    last() in ".!?" -> "$this ${words.trim()}"
    else -> "$this. ${words.trim()}"
}

private val SPACES = Regex("\\s+")

/** All the tasks heard, with the id each keeps, and what was done to them by hand. */
private data class Heard(
    val tasks: List<SpokenTask> = emptyList(), val ids: List<Int> = emptyList(),
    /** Not in the last reading: they can be in the next. */
    val gone: List<Pair<Int, SpokenTask>> = emptyList(),
    val leftOut: Set<Int> = emptySet(), val picked: Map<Int, SpaceId> = emptyMap(), val edits: Map<Int, List<SpokenEdit>> = emptyMap(),
) {
    /** With what is [found] in all that was said by now: each is the one it was already, or a [fresh] one. */
    fun again(found: List<SpokenTask>, fresh: () -> Int): Heard {
        val before = ids.zip(tasks) + gone
        val now = found.among(before.map { it.second }).map { at -> at?.let { before[it].first } ?: fresh() }
        return copy(tasks = found, ids = now, gone = before.filter { it.first !in now })
    }

    /** The ones there are to add, changed as they were by hand, with their ids. */
    fun shown(): Pair<List<Int>, List<SpokenTask>> {
        var tasks = tasks.mapIndexed { i, t -> edits[ids[i]].orEmpty().fold(t) { now, edit -> edit.on(now) } }
        ids.indices.reversed().filter { ids[it] in leftOut }.forEach { tasks = tasks.without(it) }
        return ids.filter { it !in leftOut } to tasks
    }
}

/**
 * Rambler: one speaks, and the tasks come as they go on. At every pause all that was said is read again from the start, not
 * only what is new: the last words can change the ones before ("anzi, venerdì"), and a task can be said with a pause in the
 * middle. So what is done to the tasks meanwhile, one left out or changed or its space picked, is kept apart and done again.
 *
 * One reading at a time, and in the cloud each is a request on the user's key: they wait for a pause ([PAUSE_MS]), or, for
 * who never makes one, for [LONG_MS], and for [GAP_MS] to be gone since the last. When the AI can't be asked (no connection,
 * no requests left) it isn't tried again until the end.
 */
internal class Rambler(
    private val scope: CoroutineScope,
    /** The tasks in what was said; by the rules, if asked. */
    private val read: suspend (said: String, rules: Boolean) -> SpokenTasks,
    private val inCloud: suspend () -> Boolean,
    /** Where each goes, with the space picked for it, if one is; none when there is no space at all. */
    private val place: suspend (tasks: List<SpokenTask>, picked: List<SpaceId?>) -> List<SpokenCard>,
) {
    private val state = MutableStateFlow<Spoken?>(null)
    val spoken: StateFlow<Spoken?> = state.asStateFlow()

    /** What was said before the microphone was last turned on. */
    private var before = ""
    private var listening = false
    private var all = Heard()

    private var job: Job? = null
    private var jobReads = ""
    private var pause: Job? = null
    private var long: Job? = null
    /** Not yet time to ask the cloud again. */
    private var gap: Job? = null
    private var lastId = 0
    /** The AI can't be asked: until the end the rules go on alone. */
    private var stuck = false
    /** The last words the AI read, and what it understood. */
    private var understood: Pair<String, List<SpokenTask>>? = null

    /** The words heard so far, still going on. */
    fun hear(words: String) {
        val said = before.then(words)
        val now = state.value
        if (said.isBlank() || said == now?.said) return
        listening = true
        state.value = (now ?: Spoken("")).copy(said = said)
        pause?.cancel()
        pause = readAfter(PAUSE_MS)
        if (long?.isActive != true) long = readAfter(LONG_MS)
    }

    /** All of them, now that it is over: they are read to the last. */
    fun heard(words: String) {
        listening = false
        stopWaiting()
        before = before.then(words)
        val now = (state.value ?: Spoken("")).copy(said = before)
        if (now.read == before && now.problem == null && !stuck && job?.isActive != true) { state.value = now.copy(reading = false); return }
        state.value = now.copy(reading = true)
        if (job?.isActive == true && jobReads == before && !stuck) return
        job?.cancel()
        start(last = true)
    }

    fun card(id: Int): SpokenCard? = state.value?.cards?.firstOrNull { it.id == id }

    fun leaveOut(id: Int) {
        val now = state.value ?: return
        all = all.copy(leftOut = all.leftOut + id)
        // the last one, with nothing more to come
        if (!listening && !now.reading && now.cards.all { it.id == id }) { close(); return }
        show()
    }

    fun pick(id: Int, space: SpaceId) {
        all = all.copy(picked = all.picked + (id to space))
        show()
    }

    /** Changed by hand, and sent to [space] if what was changed calls for another. */
    fun change(id: Int, edit: SpokenEdit, space: SpaceId?) {
        all = all.copy(edits = all.edits + (id to all.edits[id].orEmpty() + edit), picked = if (space == null) all.picked else all.picked + (id to space))
        show()
    }

    /** Nothing is said any more. What it gives brings all of it back, as it was, when there were tasks in it, or there could be. */
    fun close(): (() -> Unit)? {
        val now = state.value?.takeIf { it.cards.isNotEmpty() || it.unread.isNotEmpty() }
        val kept = all
        stopWaiting()
        job?.cancel()
        before = ""
        listening = false
        stuck = false
        understood = null
        all = Heard()
        state.value = null
        return now?.let {
            {
                close()
                all = kept
                state.value = it
                // the end of it may not have been read
                heard(it.said)
            }
        }
    }

    private fun readAfter(ms: Long) = scope.launch { delay(ms); gap?.join(); readNow() }

    private fun stopWaiting() { pause?.cancel(); long?.cancel() }

    private fun show() {
        scope.launch {
            val cards = placed()
            state.value = state.value?.copy(cards = cards)
        }
    }

    private suspend fun placed(): List<SpokenCard> {
        val (ids, tasks) = all.shown()
        return place(tasks, ids.map(all.picked::get)).mapIndexed { i, card -> card.copy(id = ids[i]) }
    }

    /** At a pause: a reading already going on is let finish, and the next one has all there is by then. */
    private fun readNow() {
        long?.cancel()
        val now = state.value ?: return
        if (job?.isActive != true && now.said != now.read) start(last = false)
    }

    private fun start(last: Boolean) {
        val said = state.value?.said ?: return
        jobReads = said
        job = scope.launch {
            val cloud = inCloud()
            state.value = state.value?.copy(reading = true, inCloud = cloud && (last || !stuck))
            if (cloud && !last && !stuck) gap = scope.launch { delay(GAP_MS) }
            val found = read(said, stuck && !last)
            if (found.byAi) understood = said to found.tasks
            // an answer that isn't one says nothing of the next
            stuck = found.problem != null && found.problem != AiExtraction.InvalidResponse || stuck && !found.byAi
            // what the AI understood already is better than the rules: they only add what was said since
            val tasks = understood?.takeIf { !found.byAi }?.let { (words, tasks) -> tasks.and(read(said.after(words), true).tasks) } ?: found.tasks
            all = all.again(tasks) { ++lastId }
            val cards = placed()
            // words may have come meanwhile: they are for the next reading
            val then = state.value ?: return@launch
            state.value = then.copy(read = said, cards = cards, reading = !listening && then.said != said, byAi = found.byAi, problem = found.problem)
            if (then.said == said) return@launch
            if (!listening) start(last = true) else if (pause?.isActive != true) pause = readAfter(0)
        }
    }

    private companion object {
        const val PAUSE_MS = 900L
        const val LONG_MS = 6_000L
        const val GAP_MS = 4_000L
    }
}
