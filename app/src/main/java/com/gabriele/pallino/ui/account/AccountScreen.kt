package com.gabriele.pallino.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.RoundIconButton
import com.gabriele.pallino.ui.common.EntryScope
import com.gabriele.pallino.ui.common.HoldPageGestures
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.NeutralHeader

@Composable
fun AccountRoute(factory: ViewModelProvider.Factory, onBack: () -> Unit) = EntryScope("account") {
    val viewModel: AccountViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (!state.isLoading) AccountScreen(state, viewModel, onBack)
}

/** The profile: the name, saved with a button (and kept in Pallino Cloud when signed in, from the settings). */
@Composable
fun AccountScreen(state: AccountUiState, viewModel: AccountViewModel, onBack: () -> Unit) {
    val h = NeutralHeader
    var first by remember(state.firstName) { mutableStateOf(state.firstName) }
    var last by remember(state.lastName) { mutableStateOf(state.lastName) }
    val changed = first.trim() != state.firstName || last.trim() != state.lastName
    HoldPageGestures(changed)
    Column(Modifier.fillMaxSize().background(h.bg)) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(AppIcons.Back, "Back", onBack, background = h.fill, tint = h.fg)
            Text("Profile", color = h.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (changed) {
                Pill(
                    onClick = if (first.isNotBlank()) ({ viewModel.onAction(AccountAction.NameSaved(first, last)) }) else null,
                    background = h.strong, height = 44.dp, startPad = 18.dp, endPad = 18.dp,
                ) { Text("Save", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                // outside the scroll: what can be seen ends at the keyboard, and the field being typed in comes into it
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = first, onValueChange = { first = it }, label = { Text("First name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = last, onValueChange = { last = it }, label = { Text("Last name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
