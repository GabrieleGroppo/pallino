package me.pallino.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.theme.Ink
import kotlinx.coroutines.launch

/**
 * Signing in to Pallino Cloud, or making an account (with the name in Profile, which can be changed here). The
 * server's answer stays in the sheet when something is wrong. Who forgot the password asks for a link by email here, and
 * chooses the new one on the page it opens.
 */
@Composable
fun CloudSignInDialog(
    server: String, email: String, firstName: String, lastName: String,
    onSignIn: suspend (String, String, String) -> String?,
    onRegister: suspend (String, String, String, String, String) -> String?,
    onForgotPassword: suspend (String, String) -> String?,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var registering by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(server) }
    var mail by remember { mutableStateOf(email) }
    var password by remember { mutableStateOf("") }
    var first by remember { mutableStateOf(firstName) }
    var last by remember { mutableStateOf(lastName) }
    var error by remember { mutableStateOf<String?>(null) }
    var linkAsked by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val ready = !working && address.isNotBlank() && mail.isNotBlank() && password.isNotEmpty() &&
        (!registering || (first.isNotBlank() && last.isNotBlank()))
    fun submit() {
        working = true
        error = null
        linkAsked = false
        scope.launch {
            val failed = if (registering) onRegister(address, mail, first, last, password) else onSignIn(address, mail, password)
            working = false
            if (failed == null) onDone() else error = failed
        }
    }
    fun forgotPassword() {
        linkAsked = false
        if (mail.isBlank()) { error = "Write your email first"; return }
        working = true
        error = null
        scope.launch {
            error = onForgotPassword(address, mail)
            linkAsked = error == null
            working = false
        }
    }
    AlertDialog(
        onDismissRequest = { if (!working) onDone() },
        title = { Text(if (registering) "New Pallino Cloud account" else "Sign in to Pallino Cloud") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = mail, onValueChange = { mail = it }, label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = if (registering) ({ Text("At least 15 characters") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                )
                if (registering) {
                    OutlinedTextField(
                        value = first, onValueChange = { first = it }, label = { Text("First name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = last, onValueChange = { last = it }, label = { Text("Last name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = address, onValueChange = { address = it }, label = { Text("Server") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
                if (linkAsked && !registering) Text(
                    "If there is an account with this email, a link to choose a new password is on its way. It works for an hour.",
                    fontSize = 14.sp,
                )
                if (!registering) DialogLink("Forgot password?", enabled = !working && address.isNotBlank(), onClick = ::forgotPassword)
                DialogLink(if (registering) "I have an account" else "Make an account") { registering = !registering; error = null }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = ready) { Text(if (registering) "Make account" else "Sign in") }
        },
        dismissButton = { TextButton(onClick = onDone, enabled = !working) { Text("Cancel") } },
    )
}

/** What else can be done from the sheet, as a line of text. */
@Composable
private fun DialogLink(text: String, enabled: Boolean = true, onClick: () -> Unit) = Text(
    text, color = Ink.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
    modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(vertical = 8.dp),
)
