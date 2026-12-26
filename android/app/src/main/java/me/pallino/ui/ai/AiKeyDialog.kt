package me.pallino.ui.ai

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import me.pallino.data.ai.SaveAiKeyResult
import me.pallino.data.ai.SavedAiKey
import me.pallino.ui.theme.Ink
import kotlinx.coroutines.launch

/** What to tell the user about a key for [service] that wasn't saved. */
fun SaveAiKeyResult.text(service: CloudAiUi): String? = when (this) {
    SaveAiKeyResult.Saved -> null
    SaveAiKeyResult.Blank -> "Paste a key"
    SaveAiKeyResult.Rejected -> "${service.name} didn't accept this key"
    SaveAiKeyResult.Offline -> "Couldn't reach ${service.name}. Check the connection and try again"
    is SaveAiKeyResult.Failed -> if (status == 0) "Keys can't be saved in this build" else "${service.name} answered $status. Try again later"
}

/**
 * Typing the key for [service], or taking it away. [onSave] checks it with the service and returns what went wrong, or
 * null once it's saved. The key typed is hidden and never shown again, only its last characters.
 */
@Composable
fun AiKeyDialog(service: CloudAiUi, saved: SavedAiKey?, onSave: suspend (String) -> String?, onRemove: () -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    fun submit() {
        working = true
        error = null
        scope.launch {
            val failed = onSave(key)
            working = false
            if (failed == null) onDone() else error = failed
        }
    }
    AlertDialog(
        onDismissRequest = { if (!working) onDone() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(service.logo), null, Modifier.size(24.dp))
                Text(service.keyName)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = key, onValueChange = { key = it; error = null }, singleLine = true,
                    label = { Text(if (saved == null) "API key" else "New key (now …${saved.ending})") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    enabled = !working, modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
                service.note?.let { Text(it, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
                Link("Get a key on ${service.keysPage.toUri().host}", enabled = !working) { links.openUri(service.keysPage) }
                if (saved != null) Link("Remove the key", color = Ink.Danger, enabled = !working) { onRemove(); onDone() }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !working && key.isNotBlank()) { Text(if (working) "Checking…" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDone, enabled = !working) { Text("Cancel") } },
    )
}

@Composable
private fun Link(text: String, color: androidx.compose.ui.graphics.Color = Ink.Accent, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
    )
}
