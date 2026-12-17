package me.pallino.data.sync

import me.pallino.data.projects.PendingProject
import me.pallino.data.spaces.LocalSpaces
import kotlinx.coroutines.flow.Flow

/**
 * What this phone keeps of the content sync: where it has reached on the account, what waits to be sent, and the
 * account's answers applied with the app's rules. Each operation is atomic. The sync engine works on this; the
 * database is behind it (data/sync/local).
 */
internal interface ContentSyncStore {
    /** Whether a project change here hasn't reached the account yet; emits again after every change. */
    fun pending(): Flow<Boolean>

    /** The projects the account refused as they are, by name; again after every change. */
    fun refused(): Flow<List<RefusedProject>>

    /** Whether a note change here hasn't reached the account yet; emits again after every change. */
    fun notesPending(): Flow<Boolean>

    /** Whether a task change here hasn't reached the account yet; emits again after every change. */
    fun tasksPending(): Flow<Boolean>

    /**
     * The contents this phone keeps in step from now on ([kinds]: `project`, `note`, `task`). One it didn't keep before was
     * skipped by the pages already applied: the cursor goes back to the start, so that the next sync brings it whole,
     * as a first sync does (nothing here is touched, nothing is sent until it has come). [projectIcons] changes
     * which local edits are sent, without rewinding the cursor.
     */
    suspend fun startKinds(kinds: Set<String>, projectIcons: Boolean)

    /**
     * The note changes to send, each with its ids on the account; notes never sent get their bookkeeping, and an id the
     * account can't take a UUID, first. A text changed after [quietSince] waits (someone may be writing it); a note whose
     * space isn't on the account yet waits too.
     */
    suspend fun prepareNotes(quietSince: java.time.Instant): List<PendingNote>

    /** Gives note [id] a new one (the account says another has it), with its links; it goes again as new. */
    suspend fun renewNoteId(id: String)

    /**
     * The task changes to send, tasks without a parent first, each with its ids on the account and its `who` as it
     * travels; tasks never sent get their bookkeeping, and an id the account can't take a UUID, first. A task whose space
     * isn't on the account yet waits, as does one for you in a space whose membership this phone doesn't know yet. What
     * a task points to that the account will have but hasn't yet is in [PendingTask.waitsForNote] and
     * [PendingTask.waitsForParent].
     */
    suspend fun prepareTasks(): List<PendingTask>

    /**
     * Once per account, when its server keeps the pictures of notes: the texts on the account that show pictures go
     * again, to declare them (texts sent before this app declared them), so that the account keeps their pictures.
     */
    suspend fun declarePictures()

    /** The account ("server|id") this phone was last in step with, or null. Reads nothing else. */
    suspend fun account(): String?

    /** The account's revision reached here: everything up to it has been applied. */
    suspend fun cursor(): Long

    /** Whether the first sync with this account has finished (the account's contents came before anything was sent). */
    suspend fun initialized(): Boolean

    /** The account's history [cursor] belongs to, as the account named it; null before it has. */
    suspend fun epoch(): String?

    /**
     * The account's history isn't the one this phone was in step with (its server was restored): no cursor, no
     * history, and everything here goes again from base 0, after the account's has come, as at the first sync. The
     * data and the ids on the account stay.
     */
    suspend fun reset()

    /** The project changes to send, each with its id on the account (given here, once, to those without one). */
    suspend fun prepare(): List<PendingProject>

    /**
     * Applies [delta], the answer to [sentSpaces] and [sent], and moves the cursor, in one transaction; what changed
     * here since it was sent stays to be sent. False (and nothing applied) when the phone is no longer in step with
     * [account], or when something has to wait for a later answer.
     */
    suspend fun apply(account: String, sentSpaces: LocalSpaces, sent: List<PendingProject>, delta: SyncDelta, initial: Boolean,
        sentNotes: List<PendingNote> = emptyList(), sentTasks: List<PendingTask> = emptyList()): Boolean
}
