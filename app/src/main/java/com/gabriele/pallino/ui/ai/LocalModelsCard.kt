package com.gabriele.pallino.ui.ai

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.ModelState

fun LocalModel.displayName() = when (this) {
    LocalModel.Gemma4E2B -> "Gemma 4 E2B"
    LocalModel.Qwen3Small -> "Qwen3 0.6B"
}

@Composable
fun LocalModelsCard(states: Map<LocalModel, ModelState>, onDownload: (LocalModel) -> Unit, onCancel: (LocalModel) -> Unit, onRemove: (LocalModel) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LocalModel.entries.forEach { model ->
            val state = states[model]
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(model.displayName(), style = MaterialTheme.typography.titleMedium)
                    if (state == null) Text("Model downloads unavailable") else {
                        Text("Download: ${Formatter.formatFileSize(context, state.totalBytes)} · Stored: ${Formatter.formatFileSize(context, state.installedBytes)}")
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        when {
                            state.downloadedBytes != null -> {
                                val progress = (state.downloadedBytes.toFloat() / state.totalBytes).coerceIn(0f, 1f)
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                Text("${(progress * 100).toInt()}% · ${Formatter.formatFileSize(context, state.downloadedBytes)}")
                                TextButton(onClick = { onCancel(model) }) { Text("Cancel download") }
                            }
                            state.installedBytes == state.totalBytes -> TextButton(onClick = { onRemove(model) }) { Text("Remove ${model.displayName()}") }
                            else -> TextButton(enabled = states.values.none { it.downloadedBytes != null }, onClick = { onDownload(model) }) { Text("Download ${model.displayName()}") }
                        }
                    }
                }
            }
        }
    }
}
