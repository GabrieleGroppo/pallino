package com.gabriele.pallino.ui.bookmarks

import com.gabriele.pallino.ui.projects.ProjectIcons
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.notes.TitleRule
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.capture.MenuEntry
import com.gabriele.pallino.ui.capture.SpacePill
import com.gabriele.pallino.ui.capture.Tile
import com.gabriele.pallino.ui.capture.WithMenu
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.notes.NoteText
import com.gabriele.pallino.ui.theme.NeutralHeader
import com.gabriele.pallino.ui.theme.header
import com.gabriele.pallino.ui.notes.TitleRule

/**
 * A bookmark shared from another app, written as on Add: in the colour of the space it goes in, whose pill goes on to
 * the next; the title (the page's while none is written), the link with its preview, the notes, and Save.
 */
@Composable
fun ShareBookmarkScreen(state: ShareBookmarkUiState, onAction: (ShareBookmarkAction) -> Unit, onCancel: () -> Unit) {
    BackHandler { if (!state.saving) onCancel() }
    val space = state.space
    val h = space?.header ?: NeutralHeader
    // the fields keep their cursor here; what they say goes to the model
    var url by remember { mutableStateOf(TextFieldValue(state.url)) }
    var title by remember { mutableStateOf(TextFieldValue(state.title)) }
    var notes by remember { mutableStateOf(TextFieldValue(state.notes)) }
    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val index = state.spaces.indexOfFirst { it.id == state.spaceId }
                if (state.spaces.isNotEmpty()) SpacePill(space?.name ?: "Choose a space", index, h, state.spaces, enabled = !state.saving) { s ->
                    onAction(ShareBookmarkAction.SpacePicked(s.id))
                }
                // the space's projects, as on Add: only when it has some
                if (space != null && state.spaceProjects.isNotEmpty()) ProjectPill(state, h, onAction, Modifier.weight(1f, fill = false))
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(h.fill)
                    .clickable(enabled = !state.saving, role = Role.Button, onClick = onCancel)
                    .semantics { contentDescription = "Cancel" },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Close, null, tint = h.fg, modifier = Modifier.size(20.dp)) }
        }
        val titleStyle = NoteText.title.copy(color = h.fg)
        BasicTextField(
            value = title,
            onValueChange = { title = it; onAction(ShareBookmarkAction.TitleChanged(it.text)) },
            singleLine = true, enabled = !state.saving,
            textStyle = titleStyle, cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { contentDescription = "Bookmark title" },
            decorationBox = { inner ->
                Box {
                    if (title.text.isEmpty()) {
                        val page = state.preview?.title
                        Text(page ?: "Title", style = titleStyle.copy(color = h.fg.copy(alpha = if (page != null) 0.5f else 0.8f)),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        TitleRule(h.fg.copy(alpha = 0.28f))
        BookmarkComposer(
            url, { new ->
                url = new
                onAction(ShareBookmarkAction.UrlChanged(new.text))
            },
            notes, { notes = it; onAction(ShareBookmarkAction.NotesChanged(it.text)) },
            state.preview, state.loadingPreview, state.previewProblem, h,
            onPreview = { onAction(ShareBookmarkAction.LoadPreview) },
            onUrlLeft = { onAction(ShareBookmarkAction.UrlLeft) },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        state.error?.let { Text(it, color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        Row(
            Modifier
                .align(Alignment.End)
                .height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(h.strong)
                .clickable(enabled = state.canSave, role = Role.Button) { onAction(ShareBookmarkAction.Save) }
                .alpha(if (state.canSave || state.saving) 1f else 0.5f)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Bookmark, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
            Text(
                if (state.saving) "Saving…" else space?.let { "Save to ${it.name}" } ?: "Save bookmark",
                color = h.onStrong, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** The project the bookmark goes in: a tap opens the space's projects, and "No project" once one is picked. */
@Composable
private fun ProjectPill(state: ShareBookmarkUiState, h: Header, onAction: (ShareBookmarkAction) -> Unit, modifier: Modifier) {
    val project = state.project
    val menu = buildList {
        add(MenuEntry.Header("Project in ${state.space?.name.orEmpty()}"))
        state.spaceProjects.forEach { p ->
            add(MenuEntry.Item(p.name, ProjectIcons.of(p), selected = p.id == project?.id) { onAction(ShareBookmarkAction.ProjectPicked(p.id)) })
        }
        if (project != null) {
            add(MenuEntry.Divider)
            add(MenuEntry.Item("No project", AppIcons.Close) { onAction(ShareBookmarkAction.ProjectPicked(null)) })
        }
    }
    val tile = Tile(project?.name ?: "Project", ProjectIcons.of(project), project != null, menu = menu, onClick = {})
    WithMenu(tile, modifier) { open ->
        Pill(
            onClick = { if (!state.saving) open() }, background = if (project != null) h.strong else h.fill,
            height = 44.dp, startPad = 14.dp, endPad = 14.dp,
            modifier = Modifier.semantics { contentDescription = "Project: ${project?.name ?: "none"}. Change" },
        ) {
            val fg = if (project != null) h.onStrong else h.fg
            Icon(ProjectIcons.of(project), null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                project?.name ?: "Project", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
