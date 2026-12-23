package me.pallino.ui.notes

import android.annotation.SuppressLint
import android.content.ClipData
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.AndroidClipboard
import androidx.compose.ui.platform.ClipEntry
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.logic.notes.TASK_REF_OPEN
import me.pallino.logic.notes.refsAsTodosIn

/**
 * The tasks a note's blocks can be ([me.pallino.logic.notes.TaskRef]), for whatever draws a note: each task by
 * id ([tasks]; one missing isn't here), what a tap on its box ([toggle]) or on the rest of it ([open]) does, and what
 * was last copied from a note ([clips]). Their [spaces] give each its box.
 */
@Immutable
class NoteTasks(
    val tasks: Map<String, Task>,
    val toggle: (String) -> Unit,
    val open: (String) -> Unit,
    val clips: TaskClips = TaskClips(),
    val spaces: Map<SpaceId, Space> = emptyMap(),
) {
    /** Whether task [id] is done; null when it isn't here. */
    fun doneOf(id: String): Boolean? = tasks[id]?.done

    /** The same, a tap on a task opening it with [open]. */
    fun opening(open: (String) -> Unit) = NoteTasks(tasks, toggle, open, clips, spaces)

    /** The space task [id] is in, whose shape its box has. */
    fun spaceOf(id: String): Space? = tasks[id]?.let { spaces[it.space] }
}

/** The tasks for the notes drawn under it; none: a task's block is drawn from what its line keeps. */
val LocalNoteTasks = compositionLocalOf<NoteTasks?> { null }

/**
 * What was last copied from a note with tasks in it: as it was written ([written], with the tasks' ids) and as the
 * phone's clipboard has it for other apps ([plain], their to-dos). One per app.
 */
class TaskClips {
    @Volatile var plain: String? = null
        private set
    @Volatile var written: String? = null
        private set

    fun copied(plain: String, written: String) {
        this.written = written
        this.plain = plain
    }
}

/**
 * The phone's clipboard, for a note's text field: what is copied or cut from it goes to other apps with its tasks as
 * the to-dos they stand for ("- [ ] Call Marco"), so a task's id never leaves Pallino; pasted back in a note, it is the
 * tasks again, the same ones (a task can be in several notes). An [AndroidClipboard], as Compose's text field reads the
 * phone's clipboard through one (whether Paste has text).
 */
@SuppressLint("VisibleForTests")
internal class TasksClipboard(private val system: AndroidClipboard, private val tasks: () -> NoteTasks?) : AndroidClipboard {
    override val clipboardManager: android.content.ClipboardManager get() = system.clipboardManager

    override suspend fun getClipEntry(): ClipEntry? {
        val entry = system.getClipEntry()
        val clips = tasks()?.clips ?: return entry
        val text = entry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() ?: return entry
        val written = clips.written
        return if (written != null && text == clips.plain) ClipEntry(ClipData.newPlainText("plain text", written)) else entry
    }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val text = clipEntry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (text == null || TASK_REF_OPEN !in text) return system.setClipEntry(clipEntry)
        val now = tasks()
        val plain = refsAsTodosIn(text) { id -> now?.doneOf(id.value) }
        now?.clips?.copied(plain, text)
        system.setClipEntry(ClipEntry(ClipData.newPlainText("plain text", plain)))
    }
}
