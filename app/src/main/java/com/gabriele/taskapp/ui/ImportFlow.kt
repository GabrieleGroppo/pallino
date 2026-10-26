package com.gabriele.taskapp.ui

import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Backup
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.logic.isNoteFile
import com.gabriele.taskapp.logic.notesFromZip
import com.gabriele.taskapp.logic.parseNoteMarkdown

/**
 * What a picked file turns out to be. A full backup replaces everything, so it is handed back to be confirmed;
 * notes (one .md or .pallino, or a .zip of them as "Export all notes" makes) are added to the current space right away.
 */
fun importFile(store: AppStore, toaster: Toaster, name: String, bytes: ByteArray, onBackup: (Backup.Contents) -> Unit) {
    val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    runCatching {
        if (isZip) {
            val notes = notesFromZip(bytes)
            if (notes.isEmpty()) toaster.show("No notes (.md or .pallino) in this zip") else {
                store.importNotes(notes, store.space)
                toaster.show("${notes.size} " + (if (notes.size == 1) "note" else "notes") + " imported into ${Spaces[store.space].name}")
            }
            return
        }
        val text = bytes.toString(Charsets.UTF_8)
        when {
            Backup.isBackup(text) -> onBackup(Backup.read(text))
            isNoteFile(name) -> {
                val title = name.substringBeforeLast('.').replace('-', ' ').replaceFirstChar { it.uppercase() }
                store.importNotes(listOf(parseNoteMarkdown(text, title)), store.space)
                toaster.show("Note imported into ${Spaces[store.space].name}")
            }
            else -> toaster.show("Pick a Pallino backup (.json), a note (.md or .pallino) or a zip of notes")
        }
    }.onFailure { toaster.show("Couldn’t import this file") }
}
