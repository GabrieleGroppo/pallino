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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Appearance
import com.gabriele.taskapp.data.Brand

/** First launch, or after "Erase data": the app asks who you are before anything else. */
@Composable
fun WelcomeScreen(store: AppStore, toaster: Toaster) {
    val exporter = rememberExporter(toaster)
    var first by remember { mutableStateOf(store.legacyName.orEmpty()) }
    var last by remember { mutableStateOf("") }
    var demo by remember { mutableStateOf(false) }
    // the app's own colours: dark brown on beige, like the icon; in the dark theme the other way round
    val dark = Appearance.dark
    val page = if (dark) Brand.Brown else Brand.Beige
    val ink = if (dark) Brand.Beige else Brand.Brown
    val fill = Color.White.copy(alpha = if (dark) 0.08f else 0.35f)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = ink, unfocusedTextColor = ink,
        focusedBorderColor = ink, unfocusedBorderColor = ink.copy(alpha = 0.55f),
        focusedLabelColor = ink, unfocusedLabelColor = ink.copy(alpha = 0.8f),
        cursorColor = ink,
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // the dot of the icon, on the beige around it (the page, or its own ring on the dark one)
        if (dark) PallinoLogo(size = 64.dp)
        else Box(Modifier.size(56.dp).background(Brand.Dot, CircleShape).semantics { contentDescription = "Pallino" })
        Spacer(Modifier.height(8.dp))
        Text("Welcome to Pallino", color = ink, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        Text("Tasks and notes, sorted by space. Everything stays on this phone.", color = ink.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 22.sp)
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
                color = ink, fontSize = 15.sp, lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().background(fill, RoundedCornerShape(16.dp)).padding(16.dp),
            )
        } else Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(fill)
                .toggleable(value = demo, role = Role.Switch) { demo = it }
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Start with sample data", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("A few tasks and notes to try things out. You can erase them later.", color = ink.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 18.sp)
            }
            Switch(
                checked = demo, onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = ink, checkedThumbColor = page,
                    uncheckedTrackColor = Color.Transparent, uncheckedThumbColor = ink.copy(alpha = 0.7f), uncheckedBorderColor = ink.copy(alpha = 0.7f),
                ),
            )
        }
        Spacer(Modifier.height(8.dp))
        val ready = first.isNotBlank()
        Pill(
            onClick = if (ready) ({ store.completeOnboarding(first, last, if (own) null else demo) }) else null,
            background = if (ready) ink else ink.copy(alpha = 0.15f),
            height = 56.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Text("Start", color = if (ready) page else ink.copy(alpha = 0.55f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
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
            Text("Restore a backup", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
        }
        Text("Offline beta · nothing leaves the phone unless you export it.", color = ink.copy(alpha = 0.75f), fontSize = 12.sp)
    }
}
