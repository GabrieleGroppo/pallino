package com.gabriele.pallino.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.PallinoLogo
import com.gabriele.pallino.ui.PallinoWordmark
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Brand
import com.gabriele.pallino.ui.theme.Ink

/** About Pallino, from its logo at the top of the side menu: the version, and how much is kept on this device. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PallinoInfoSheet(counts: DataCounts, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PallinoLogo()
                // on the sheet, not on the space's colour as in the menu: white letters would vanish in the light theme
                PallinoWordmark(color = Ink.Wordmark, dotColor = Brand.Beige)
            }
            Text("Version $version", color = Ink.Muted)
            Text("Your data on this device", color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text("Tasks: ${counts.openTasks} open · ${counts.doneTasks} completed", color = Ink.Muted)
            Text("${counts.notes} notes · ${counts.archived} archived · ${counts.templates} templates", color = Ink.Muted)
            Text("${counts.spaces} spaces · ${counts.projects} projects", color = Ink.Muted)
            Pill(onClick = onDismiss, background = Ink.Accent, height = 48.dp, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                Text("Done", color = Ink.OnAccent)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
