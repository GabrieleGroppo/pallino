package com.gabriele.pallino.ui.bookmarks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.main

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareBookmarkScreen(state: ShareBookmarkUiState, onAction: (ShareBookmarkAction) -> Unit, onCancel: () -> Unit) {
    BackHandler { if (!state.saving) onCancel() }
    Surface(color = Ink.Surface) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Bookmark, null, tint = Ink.Text)
                Text("Save bookmark", color = Ink.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onCancel, enabled = !state.saving) { Icon(AppIcons.Close, "Cancel", tint = Ink.Text) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Space", color = Ink.Muted, fontSize = 14.sp)
                if (state.isLoading) CircularProgressIndicator(Modifier.size(24.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.spaces.forEach { space ->
                        val selected = state.spaceId == space.id
                        FilterChip(selected = selected, enabled = !state.saving,
                            onClick = { onAction(ShareBookmarkAction.SpacePicked(space.id)) },
                            label = { Text(space.name) },
                            leadingIcon = if (selected) ({ Icon(AppIcons.Check, null, Modifier.size(16.dp)) }) else null,
                            modifier = Modifier.semantics { contentDescription = "Space: ${space.name}" },
                        )
                    }
                }
                if (!state.isLoading && state.space == null) Text("Choose an available space", color = Ink.Danger)
                OutlinedTextField(value = state.url, onValueChange = {
                        val pasted = it.length - state.url.length > 1
                        onAction(ShareBookmarkAction.UrlChanged(it))
                        if (pasted) onAction(ShareBookmarkAction.UrlLeft)
                    },
                    keyboardActions = KeyboardActions(onDone = { onAction(ShareBookmarkAction.UrlLeft); defaultKeyboardAction(ImeAction.Done) }),
                    label = { Text("Link") }, placeholder = { Text("https://…") }, singleLine = true, enabled = !state.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth())
                if (state.url.isBlank()) Text("No web link found. Paste a link to save a bookmark.", color = Ink.Muted, fontSize = 13.sp)
                OutlinedTextField(value = state.title, onValueChange = { onAction(ShareBookmarkAction.TitleChanged(it)) },
                    label = { Text("Title (optional)") }, placeholder = { Text(state.preview?.title ?: "Page title") },
                    singleLine = true, enabled = !state.saving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = state.notes, onValueChange = { onAction(ShareBookmarkAction.NotesChanged(it)) },
                    label = { Text("Notes (optional)") }, enabled = !state.saving, modifier = Modifier.fillMaxWidth(), maxLines = 4)
                if (state.loadingPreview) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Loading preview…", color = Ink.Muted, fontSize = 13.sp)
                    }
                }
                if (state.previewProblem) {
                    Text("Preview unavailable. You can still save the link.", color = Ink.Muted, fontSize = 13.sp)
                    TextButton(onClick = { onAction(ShareBookmarkAction.LoadPreview) }, enabled = !state.saving) { Text("Retry preview") }
                }
                state.preview?.let { BookmarkWebPreview(it, Ink.Text) }
            }
            state.error?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
            Button(onClick = { onAction(ShareBookmarkAction.Save) }, enabled = state.canSave,
                colors = ButtonDefaults.buttonColors(containerColor = state.space?.main ?: Ink.Accent, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (state.saving) "Saving…" else state.space?.let { "Save to ${it.name}" } ?: "Save bookmark", fontSize = 16.sp)
            }
        }
    }
}
