package com.gabriele.pallino.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.ai.SaveAiKeyResult
import com.gabriele.pallino.data.ai.SavedAiKey
import com.gabriele.pallino.ui.theme.Ink
import kotlinx.coroutines.launch

/** Where a key is made, for the link in the dialog. */
private const val KEYS_PAGE = "https://aistudio.google.com/apikey"

/** What to tell the user about a key that wasn't saved. */
fun SaveAiKeyResult.text(): String? = when (this) {
    SaveAiKeyResult.Saved -> null
    SaveAiKeyResult.Blank -> "Paste a key"
    SaveAiKeyResult.Rejected -> "Google didn't accept this key"
    SaveAiKeyResult.Offline -> "Couldn't reach Google. Check the connection and try again"
    is SaveAiKeyResult.Failed -> if (status == 0) "Keys can't be saved in this build" else "Google AI Studio answered $status. Try again later"
}

/**
 * Typing the Google AI Studio key, or taking it away. [onSave] checks it with Google and returns what went wrong, or
 * null once it's saved. The key typed is hidden and never shown again, only its last characters.
 */
@Composable
fun AiKeyDialog(saved: SavedAiKey?, onSave: suspend (String) -> String?, onRemove: () -> Unit, onDone: () -> Unit) {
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
        title = { Text("Google AI Studio key") },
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
                Link("Get a key on aistudio.google.com", enabled = !working) { links.openUri(KEYS_PAGE) }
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
