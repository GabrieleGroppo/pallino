package me.pallino.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.pallino.data.Task
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Header
import me.pallino.ui.theme.Ink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinkedTasksSheet(
    tasks: List<Task>, h: Header, onAdd: suspend (String) -> Boolean, onOpen: (Task) -> Unit, onDismiss: () -> Unit,
) {
    val actions = LocalNoteTasks.current
    var title by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun add() {
        if (saving || title.isBlank()) return
        val text = title
        saving = true
        scope.launch {
            try {
                if (onAdd(text) && title == text) title = ""
            } finally { saving = false }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Ink.Elevated,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Linked tasks", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                title, { title = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("New task") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = {
                    IconButton(onClick = ::add, enabled = !saving && title.isNotBlank()) { Icon(AppIcons.Plus, "Add task") }
                },
            )
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tasks, key = { it.id.value }) { task ->
                    NoteTaskBlock(
                        task, task.title, h, space = actions?.spaces?.get(task.space),
                        onToggle = { actions?.toggle?.invoke(task.id.value) }, onOpen = { onOpen(task) },
                    )
                }
            }
        }
    }
}
