package com.gabriele.pallino.ui.sharing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.ui.theme.Ink
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Joining a shared space, from an invitation's link: [key] keeps one ViewModel per link. Closes itself once in. */
@Composable
fun JoinSpaceRoute(factory: ViewModelProvider.Factory, key: String, onDone: () -> Unit) {
    val viewModel: JoinSpaceViewModel = viewModel(key = key, factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.joined) { if (state.joined) onDone() }
    JoinSpaceDialog(state, viewModel::onAction, onDone)
}

@Composable
fun JoinSpaceDialog(state: JoinSpaceUiState, onAction: (JoinSpaceAction) -> Unit, onDismiss: () -> Unit) {
    val preview = state.preview
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview?.let { "Join ${it.spaceName}?" } ?: "Join a shared space") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview == null) {
                    Text("Paste the link of the invitation you were sent, open it on this phone, or scan its QR code with the camera.", fontSize = 14.sp)
                    OutlinedTextField(
                        value = state.link, onValueChange = { onAction(JoinSpaceAction.LinkChanged(it)) },
                        label = { Text("Invitation link") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    val until = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(preview.expiresAt.atZone(ZoneId.systemDefault()))
                    Text(
                        "${preview.ownerName} invites you to ${preview.spaceName}" +
                            (if (preview.members > 1) ", with ${preview.members - 1} " + (if (preview.members == 2) "other" else "others") else "") +
                            ". Everyone in it sees and changes its projects, tasks and notes.",
                        fontSize = 14.sp,
                    )
                    Text("On ${preview.server.ifBlank { "this server" }} · valid until $until", color = Ink.Muted, fontSize = 13.sp)
                    OutlinedTextField(
                        value = state.name, onValueChange = { onAction(JoinSpaceAction.NameChanged(it)) },
                        label = { Text("Your name in ${preview.spaceName}") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.problem?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
            }
        },
        confirmButton = {
            if (preview == null) {
                TextButton(enabled = !state.busy && state.link.isNotBlank(), onClick = { onAction(JoinSpaceAction.Look) }) { Text("Next") }
            } else {
                TextButton(enabled = !state.busy, onClick = { onAction(JoinSpaceAction.Join) }) { Text("Join") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
