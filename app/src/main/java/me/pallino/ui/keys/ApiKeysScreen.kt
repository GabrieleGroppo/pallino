package me.pallino.ui.keys

import androidx.compose.ui.semantics.heading
import me.pallino.ui.pageSheet
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.pallino.data.Space
import me.pallino.data.keys.ApiKey
import me.pallino.data.keys.KeyAction
import me.pallino.data.keys.KeyKind
import me.pallino.data.keys.KeyOffer
import me.pallino.ui.AppIcons
import me.pallino.ui.FilterChoices
import me.pallino.ui.Pill
import me.pallino.ui.RoundIconButton
import me.pallino.ui.common.EntryScope
import me.pallino.ui.common.HoldPageGestures
import me.pallino.ui.common.LocalMessages
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.NeutralHeader

@Composable
fun ApiKeysRoute(factory: ViewModelProvider.Factory, onBack: () -> Unit) = EntryScope("keys") {
    val viewModel: ApiKeysViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ApiKeysScreen(state, viewModel::onAction, onBack)
}

/**
 * Connections: the account's API keys, for programs that act for it (an MCP server, a script): the list, and a key being made or
 * changed with what it may do space by space. A key just made shows its secret once.
 */
@Composable
fun ApiKeysScreen(state: ApiKeysUiState, onAction: (ApiKeysAction) -> Unit, onBack: () -> Unit) {
    val h = NeutralHeader
    val editor = state.editor
    BackHandler(enabled = editor != null) { onAction(ApiKeysAction.EditorClosed) }
    Column(Modifier.fillMaxSize().background(h.bg)) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(AppIcons.Back, "Back", { if (editor != null) onAction(ApiKeysAction.EditorClosed) else onBack() }, background = h.fill, tint = h.fg)
            Text(
                when {
                    editor == null -> "Connections"
                    editor.isNew -> "New key"
                    else -> "Key"
                },
                color = h.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            when {
                editor != null -> Pill(
                    onClick = if (editor.canSave) ({ onAction(ApiKeysAction.Save) }) else null,
                    background = if (editor.canSave) h.strong else h.strong.copy(alpha = 0.4f), startPad = 18.dp, endPad = 18.dp,
                ) { Text(if (editor.isNew) "Make" else "Save", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                state.offer != null && !state.isLoading && state.problem == null -> Pill(
                    onClick = { onAction(ApiKeysAction.NewKey) }, background = h.strong, startPad = 14.dp, endPad = 18.dp,
                ) {
                    Icon(AppIcons.Plus, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
                    Text("New", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pageSheet()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (editor == null) {
                Text("API keys", color = Ink.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
                Text(
                    "With a key another program, such as an MCP server or a script, reads and writes in Pallino for you, only where you let it.",
                    color = Ink.Muted, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
                KeyList(state, onAction)
            } else KeyEditorPage(state, editor, onAction)
        }
    }
    state.secret?.let { SecretDialog(it) { onAction(ApiKeysAction.SecretShown) } }
}

@Composable
private fun KeyList(state: ApiKeysUiState, onAction: (ApiKeysAction) -> Unit) {
    when {
        state.isLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Ink.Muted, modifier = Modifier.size(28.dp))
        }
        // signed out, or on a server without keys
        state.offer == null -> Text(
            "Keys need Pallino Cloud: turn it on in Profile and settings.", color = Ink.Text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        state.problem != null -> {
            Text(state.problem, color = Ink.Danger, fontSize = 15.sp)
            TextButton(onClick = { onAction(ApiKeysAction.Reload) }) { Text("Try again") }
        }
        state.keys.isEmpty() -> Text("No API keys", color = Ink.Muted, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 4.dp))
        else -> state.keys.forEach { key -> KeyRow(key, state) { onAction(ApiKeysAction.Open(key.id)) } }
    }
}

@Composable
private fun KeyRow(key: ApiKey, state: ApiKeysUiState, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.Key, null, tint = if (key.expired) Ink.Danger else Ink.Text, modifier = Modifier.size(18.dp))
            Text(key.name, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(reachOf(key, state.spaces), color = Ink.Muted, fontSize = 14.sp)
        Text(usageOf(key, state.today, state.zone), color = if (key.expired) Ink.Danger else Ink.Faint, fontSize = 13.sp)
    }
}

@Composable
private fun KeyEditorPage(state: ApiKeysUiState, editor: KeyEditor, onAction: (ApiKeysAction) -> Unit) {
    var confirmRevoke by rememberSaveable { mutableStateOf(false) }
    // a key half made
    HoldPageGestures()
    OutlinedTextField(
        value = editor.name, onValueChange = { onAction(ApiKeysAction.NameChanged(it)) }, label = { Text("Name") }, singleLine = true,
        enabled = !editor.working, modifier = Modifier.fillMaxWidth(),
    )
    val original = editor.original
    if (original == null) {
        FilterChoices("Expires", KeyExpiry.entries.map { it.label() to it }, editor.expiry, Ink.Accent, Ink.OnAccent) {
            onAction(ApiKeysAction.ExpiryChanged(it))
        }
    } else {
        Text(madeOf(original, state.today, state.zone), color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
    val offer = state.offer
    if (offer != null) {
        if (state.spaces.isEmpty()) {
            Text("No space on this phone is in Pallino Cloud yet", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }
        state.spaces.forEach { space -> SpaceAccess(space, offer, editor.access[space.id].orEmpty(), enabled = !editor.working, onAction) }
    }
    val elsewhere = original?.otherSpaces ?: 0
    if (elsewhere > 0) {
        Text(
            if (elsewhere == 1) "It also reaches 1 space not on this phone, which stays as it is"
            else "It also reaches $elsewhere spaces not on this phone, which stay as they are",
            color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
    if (editor.needsPassword) {
        OutlinedTextField(
            value = editor.password, onValueChange = { onAction(ApiKeysAction.PasswordChanged(it)) }, label = { Text("Password") },
            singleLine = true, enabled = !editor.working, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
    }
    editor.problem?.let { Text(it, color = Ink.Danger, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
    if (original != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Ink.Chip)
                .clickable(role = Role.Button, enabled = !editor.working) { confirmRevoke = true }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Trash, null, tint = Ink.Danger, modifier = Modifier.size(20.dp))
            Text("Revoke key", color = Ink.Danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        if (confirmRevoke) {
            AlertDialog(
                onDismissRequest = { confirmRevoke = false },
                title = { Text("Revoke “${original.name}”?") },
                text = { Text("Whatever uses it is refused from its next request.") },
                confirmButton = {
                    TextButton(onClick = { confirmRevoke = false; onAction(ApiKeysAction.Revoke(original.id)) }) { Text("Revoke", color = Ink.Danger) }
                },
                dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") } },
            )
        }
    }
}

/** What the key may do in [space]: for each kind, its actions as chips to turn on and off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceAccess(
    space: Space, offer: KeyOffer, access: Map<KeyKind, Set<KeyAction>>, enabled: Boolean, onAction: (ApiKeysAction) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.Chip).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(space.name, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        offer.actions.forEach { (kind, actions) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(kind.label(), color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEach { action ->
                        ActionChip("${space.name}, ${kind.label()}", action.label(), action in access[kind].orEmpty(), enabled) {
                            onAction(ApiKeysAction.ActionToggled(space.id, kind, action))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(group: String, label: String, on: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .height(40.dp)
            .clip(shape)
            .background(if (on) Ink.Accent else Color.Transparent)
            .border(1.dp, if (on) Ink.Accent else Ink.Outline, shape)
            .toggleable(value = on, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = "$group: $label" }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (on) Ink.OnAccent else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * The secret of the key just made: only Done closes it, as it is never shown again. Kept out of screenshots and of
 * the recent apps.
 */
@Composable
private fun SecretDialog(secret: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val messages = LocalMessages.current
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Key made") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectionContainer {
                    Text(
                        secret, color = Ink.Text, fontFamily = FontFamily.Monospace, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink.Chip).padding(12.dp),
                    )
                }
                Text("Copy it now: it won't be shown again.", color = Ink.Muted, fontSize = 14.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                copySecret(context, secret)
                // Android 13 and later say so themselves
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) messages?.show("Key copied")
            }) { Text("Copy") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}

/** On the clipboard as sensitive: the keyboard's clipboard and the system's preview don't show it. */
private fun copySecret(context: Context, secret: String) {
    val clip = ClipData.newPlainText("Pallino API key", secret)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
