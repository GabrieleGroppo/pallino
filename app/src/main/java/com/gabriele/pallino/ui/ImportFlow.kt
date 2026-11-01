package com.gabriele.pallino.ui

import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.logic.isNoteFile
import com.gabriele.pallino.logic.notesFromZip
import com.gabriele.pallino.logic.parseNoteMarkdown

/**
 * What a picked file turns out to be. A backup is handed back, to be confirmed and then added ([addBackup]);
 * notes (one .md or .pallino, or a .zip of them as "Export all notes" makes) are added to the current space right away.
 */
fun importFile(store: AppStore, toaster: Toaster, name: String, bytes: ByteArray, onBackup: (Backup.Contents) -> Unit) {
    val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    runCatching {
        if (isZip) {
            val notes = notesFromZip(bytes)
            if (notes.isEmpty()) toaster.show("No notes (.md or .pallino) in this zip") else {
                store.importNotes(notes, store.space)
                toaster.show("${notes.size} " + (if (notes.size == 1) "note" else "notes") + " imported into ${spaceFor(store.space).name}")
            }
            return
        }
        val text = bytes.toString(Charsets.UTF_8)
        when {
            Backup.isBackup(text) -> onBackup(Backup.read(text))
            isNoteFile(name) -> {
                val title = name.substringBeforeLast('.').replace('-', ' ').replaceFirstChar { it.uppercase() }
                store.importNotes(listOf(parseNoteMarkdown(text, title)), store.space)
                toaster.show("Note imported into ${spaceFor(store.space).name}")
            }
            else -> toaster.show("Pick a Pallino backup (.json), a note (.md or .pallino) or a zip of notes")
        }
    }.onFailure { toaster.show("Couldn’t import this file") }
}

/** Adds a backup to what's on the phone ([AppStore.importBackup]) and says how much came in. */
fun addBackup(store: AppStore, toaster: Toaster, backup: Backup.Contents) {
    val (tasks, notes) = store.importBackup(backup)
    fun count(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"
    val added = listOfNotNull(count(tasks, "task").takeIf { tasks > 0 }, count(notes, "note").takeIf { notes > 0 })
    toaster.show(if (added.isEmpty()) "Nothing new: it was all here already" else added.joinToString(" and ") + " added")
}
