package com.gabriele.pallino.ui

import androidx.compose.foundation.clickable
import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Spaces

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PallinoInfoSheet(store: AppStore, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    val notes = store.notes.count { !it.isTemplate && !it.archived }
    val archived = store.notes.count { !it.isTemplate && it.archived }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PallinoLogo()
                PallinoWordmark(
                    color = if (Appearance.lowColour && !Appearance.dark) Brand.Brown else Color.White,
                    dotColor = if (Appearance.lowColour) Brand.Beige else Color.White,
                )
            }
            //Text("Pallino", color = Ink.Text, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            Text("Version $version", color = Ink.Muted)
            Text("Your data on this device", color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text("Tasks: ${store.tasks.count { !it.done }} open · ${store.tasks.count { it.done }} completed", color = Ink.Muted)
            Text("$notes notes · $archived archived · ${store.notes.count { it.isTemplate }} templates", color = Ink.Muted)
            Text("${Spaces.size} spaces · ${store.projects.size} projects", color = Ink.Muted)
            Pill(onClick = onDismiss, background = Ink.Accent, height = 48.dp, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f)); Text("Done", color = Ink.OnAccent); Spacer(Modifier.weight(1f))
            }
        }
    }
}
