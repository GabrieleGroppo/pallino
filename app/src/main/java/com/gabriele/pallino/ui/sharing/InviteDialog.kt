package com.gabriele.pallino.ui.sharing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.sharing.Invitation
import com.gabriele.pallino.logic.sharing.InvitationLink
import com.gabriele.pallino.ui.theme.Ink
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * An invitation to [spaceName] just made: its QR code, to scan from another phone with Pallino (it opens the app's
 * Join, not the server's page), and its link, to send. The link
 * can't be read again once this is closed (the server keeps only its fingerprint), so it says so.
 */
@Composable
fun InviteDialog(spaceName: String, invitation: Invitation, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val until = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(invitation.expiresAt.atZone(ZoneId.systemDefault()))
    AlertDialog(
        // a tap outside would lose the link
        onDismissRequest = {},
        title = { Text("Invite to $spaceName") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // the QR code opens the app, not a browser: whoever scans it joins on their own account's server
                QrImage(
                    InvitationLink.forApp(invitation.link) ?: invitation.link, "QR code of the invitation to $spaceName",
                    Modifier.fillMaxWidth().widthIn(max = 280.dp),
                )
                Text(
                    "One person with a Pallino Cloud account on this server can join with it, until $until. " +
                        "They see everything in $spaceName and can change its projects; only you can rename it or remove people.",
                    fontSize = 14.sp,
                )
                Text(invitation.link, color = Ink.Muted, fontSize = 12.sp)
                Text("The link can't be shown again once this closes: send it now, or make another later.", color = Ink.Faint, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { share(context, spaceName, invitation.link) }) { Text("Send link") } },
        dismissButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { copy(context, invitation.link) }) { Text("Copy") }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
    )
}

private fun share(context: Context, spaceName: String, link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Join $spaceName on Pallino")
        .putExtra(Intent.EXTRA_TEXT, "Join $spaceName on Pallino: $link")
    context.startActivity(Intent.createChooser(send, "Send the invitation"))
}

private fun copy(context: Context, link: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Pallino invitation", link))
}
