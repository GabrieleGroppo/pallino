package com.gabriele.pallino.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.theme.Ink
import kotlinx.coroutines.launch

/**
 * Deleting the Pallino Cloud account, with its password again. What the server says (a wrong password) stays in the
 * dialog; this phone keeps everything.
 */
@Composable
fun DeleteCloudAccountDialog(email: String, onDelete: suspend (String) -> String?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!working) onDone() },
        title = { Text("Delete Pallino Cloud account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$email and what Pallino Cloud keeps for it are deleted, and every phone is signed out. This phone keeps all its data.")
                OutlinedTextField(
                    value = password, onValueChange = { password = it; error = null }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    working = true
                    scope.launch {
                        val failed = onDelete(password)
                        working = false
                        if (failed == null) onDone() else error = failed
                    }
                },
                enabled = !working && password.isNotEmpty(),
            ) { Text("Delete", color = Ink.Danger) }
        },
        dismissButton = { TextButton(onClick = onDone, enabled = !working) { Text("Cancel") } },
    )
}
