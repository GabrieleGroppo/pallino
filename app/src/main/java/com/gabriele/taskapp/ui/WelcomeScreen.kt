package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Spaces

/** First launch, or after "Erase data": the app asks who you are before anything else. */
@Composable
fun WelcomeScreen(store: AppStore, toaster: Toaster) {
    val exporter = rememberExporter(toaster)
    var first by remember { mutableStateOf(store.legacyName.orEmpty()) }
    var last by remember { mutableStateOf("") }
    var demo by remember { mutableStateOf(false) }
    val brand = Spaces[0]
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
        focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
        focusedLabelColor = Color.White, unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
        cursorColor = Color.White,
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(brand.main)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.size(56.dp).background(Color.White, CircleShape))
        Spacer(Modifier.height(8.dp))
        Text("Welcome to Pallino", color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        Text("Tasks and notes, sorted by space. Everything stays on this phone.", color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = first, onValueChange = { first = it }, label = { Text("First name") }, singleLine = true,
            colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            value = last, onValueChange = { last = it }, label = { Text("Last name") }, singleLine = true,
            colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        )
        val own = remember { store.hasOwnData }
        if (own) {
            Text(
                "Your ${store.tasks.size} tasks and ${store.notes.size} notes are already here and stay as they are.",
                color = Color.White, fontSize = 15.sp, lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().background(OnColorFill, RoundedCornerShape(16.dp)).padding(16.dp),
            )
        } else Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(OnColorFill)
                .toggleable(value = demo, role = Role.Switch) { demo = it }
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Start with sample data", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("A few tasks and notes to try things out. You can erase them later.", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 18.sp)
            }
            Switch(
                checked = demo, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = brand.main, uncheckedTrackColor = Color.Transparent),
            )
        }
        Spacer(Modifier.height(8.dp))
        val ready = first.isNotBlank()
        Pill(
            onClick = if (ready) ({ store.completeOnboarding(first, last, if (own) null else demo) }) else null,
            background = if (ready) Color.White else Color.White.copy(alpha = 0.4f),
            height = 56.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Text("Start", color = if (ready) brand.dark else brand.main, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
        }
        Pill(
            onClick = {
                exporter.openFile { name, bytes ->
                    importFile(store, toaster, name, bytes) { backup ->
                        store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
                        toaster.show("Backup restored")
                    }
                }
            },
            background = Color.Transparent,
            height = 52.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Text("Restore a backup", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
        }
        Text("Offline beta · nothing leaves the phone unless you export it.", color = Ink.NeutralContainer.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}
