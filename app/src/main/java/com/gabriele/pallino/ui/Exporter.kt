package com.gabriele.pallino.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.gabriele.pallino.data.logProblem

/** Moves data in and out of the app: share sheet, files the user saves, files the user picks to import. */
class Exporter(
    val share: (subject: String, text: String) -> Unit,
    val saveMarkdown: (fileName: String, text: String) -> Unit,
    val saveZip: (fileName: String, bytes: ByteArray) -> Unit,
    val saveJson: (fileName: String, text: String) -> Unit,
    /** A .pallino note, or a zip of them goes through [saveZip]. */
    val savePallino: (fileName: String, text: String) -> Unit,
    /** Lets the user pick a file; calls back with its name and contents. */
    val openFile: (onPicked: (name: String, bytes: ByteArray) -> Unit) -> Unit,
)

@Composable
fun rememberExporter(toaster: Toaster): Exporter {
    val context = LocalContext.current
    // what the next "save as" writes, once the user has chosen where
    val pending = remember { arrayOfNulls<ByteArray>(1) }
    // who gets the next picked file
    val picked = remember { arrayOfNulls<(String, ByteArray) -> Unit>(1) }

    fun write(uri: Uri?) {
        val bytes = pending[0] ?: return
        pending[0] = null
        if (uri == null) return
        runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
            .onSuccess { toaster.show("Exported") }
            .onFailure { logProblem("saving $uri", it); toaster.show("Couldn’t save the file") }
    }

    fun read(uri: Uri?) {
        val callback = picked[0] ?: return
        picked[0] = null
        if (uri == null) return
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
            name to (context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0))
        }.onSuccess { (name, bytes) -> callback(name, bytes) }
            .onFailure { logProblem("reading $uri", it); toaster.show("Couldn’t read the file") }
    }

    val md = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { write(it) }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { write(it) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { write(it) }
    // no registered type for .pallino: a generic one keeps the name as given
    val pallino = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { write(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { read(it) }

    return remember(context) {
        Exporter(
            share = { subject, text ->
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, subject)
                    .putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Share note"))
            },
            saveMarkdown = { name, text ->
                pending[0] = text.toByteArray(Charsets.UTF_8)
                md.launch(name)
            },
            saveZip = { name, bytes ->
                pending[0] = bytes
                zip.launch(name)
            },
            saveJson = { name, text ->
                pending[0] = text.toByteArray(Charsets.UTF_8)
                json.launch(name)
            },
            savePallino = { name, text ->
                pending[0] = text.toByteArray(Charsets.UTF_8)
                pallino.launch(name)
            },
            openFile = { onPicked ->
                picked[0] = onPicked
                // some file managers label .md and .json files loosely, so accept any type and check the contents
                open.launch(arrayOf("*/*"))
            },
        )
    }
}
