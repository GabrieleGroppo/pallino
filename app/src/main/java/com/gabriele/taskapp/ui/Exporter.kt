package com.gabriele.taskapp.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Sends notes out of the app: share sheet, or a file the user picks a place for. */
class Exporter(
    val share: (subject: String, text: String) -> Unit,
    val saveMarkdown: (fileName: String, text: String) -> Unit,
    val saveZip: (fileName: String, bytes: ByteArray) -> Unit,
)

@Composable
fun rememberExporter(toaster: Toaster): Exporter {
    val context = LocalContext.current
    // what the next "save as" writes, once the user has chosen where
    val pending = remember { arrayOfNulls<ByteArray>(1) }

    fun write(uri: Uri?) {
        val bytes = pending[0] ?: return
        pending[0] = null
        if (uri == null) return
        runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
            .onSuccess { toaster.show("Exported") }
            .onFailure { toaster.show("Couldn’t save the file") }
    }

    val md = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { write(it) }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { write(it) }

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
        )
    }
}
