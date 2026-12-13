package com.gabriele.pallino.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.common.EntryScope
import com.gabriele.pallino.ui.profile.CloudSignInDialog
import com.gabriele.pallino.ui.rememberExporter
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Brand
import com.gabriele.pallino.ui.theme.DisplayFamily
import com.gabriele.pallino.ui.PallinoLogo
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset

/** First launch, or after erasing this phone: choose Pallino Cloud or a local profile. */
@Composable
fun WelcomeRoute(factory: ViewModelProvider.Factory, toaster: Toaster) = EntryScope("welcome") {
    val viewModel: WelcomeViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var signingIn by rememberSaveable { mutableStateOf(false) }
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    if (!state.isLoading) WelcomeScreen(
        state, viewModel::onAction, toaster,
        onConnect = { firstName, lastName -> first = firstName; last = lastName; signingIn = true },
        connecting = signingIn,
    )
    if (signingIn && !state.isLoading) CloudSignInDialog(
        server = state.defaultServer, email = "", firstName = first, lastName = last,
        onSignIn = viewModel::signIn, onRegister = viewModel::register, onDone = { signingIn = false },
    )
}

@Composable
fun WelcomeScreen(
    state: WelcomeUiState,
    onAction: (WelcomeAction) -> Unit,
    toaster: Toaster,
    onConnect: (String, String) -> Unit,
    connecting: Boolean = false,
) {
    val exporter = rememberExporter(toaster)
    var online by rememberSaveable { mutableStateOf(true) }
    var first by rememberSaveable { mutableStateOf(state.legacyName) }
    var last by rememberSaveable { mutableStateOf("") }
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
        Modifier.fillMaxSize().background(page)
            // a soft glow from the top, as of light on the paper
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = if (dark) 0.07f else 0.32f), Color.Transparent), center = Offset(0f, 0f), radius = 1400f))
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PallinoLogo(size = 56.dp, modifier = Modifier.clip(RoundedCornerShape(18.dp)))
        Text(
            "Welcome to Pallino", color = ink, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = DisplayFamily, letterSpacing = (-0.8).sp,
        )
        Text("Tasks and notes, sorted by space. Choose how to start.", color = ink.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 22.sp)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WelcomeModeCard(true, online, ink, fill, Modifier.weight(1f), animate = !connecting) { online = true }
            WelcomeModeCard(false, !online, ink, fill, Modifier.weight(1f)) { online = false }
        }
        Text(
            if (online) "Sync your profile, spaces and projects with Pallino Cloud."
            else "No account needed. You can connect to Cloud later.",
            color = ink.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 21.sp,
        )
        if (!online) {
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
        }
        if (state.hasOwnData) {
            Text(
                "Your ${state.tasks} tasks and ${state.notes} notes are already here and stay as they are.",
                color = ink, fontSize = 15.sp, lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().background(fill, RoundedCornerShape(16.dp)).padding(16.dp),
            )
        }
        val ready = online || first.isNotBlank()
        Pill(
            onClick = if (!ready) null else ({
                if (online) onConnect(first, last) else onAction(WelcomeAction.Started(first, last))
            }),
            background = if (ready) ink else ink.copy(alpha = 0.15f),
            height = 56.dp, modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                if (online) "Connect to Pallino Cloud" else "Continue offline",
                color = if (ready) page else ink.copy(alpha = 0.55f), fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
        }
        Pill(
            onClick = { exporter.openFile { name, bytes -> onAction(WelcomeAction.FileImported(name, bytes)) } },
            background = Color.Transparent, height = 52.dp, modifier = Modifier.fillMaxWidth(),
        ) {
            Spacer(Modifier.weight(1f))
            Text("Restore a backup or the demo", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun WelcomeModeCard(
    online: Boolean, selected: Boolean, ink: Color, fill: Color, modifier: Modifier, animate: Boolean = true, onSelect: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.clip(shape).background(fill)
            .border(if (selected) 2.dp else 1.dp, ink.copy(alpha = if (selected) 1f else 0.2f), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WelcomeModeIllustration(online, ink, Modifier.fillMaxWidth().height(144.dp), animate)
        Text(if (online) "Online" else "Offline", color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = DisplayFamily)
        Text(if (online) "Pallino Cloud" else "On this phone", color = ink.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}
