package com.gabriele.pallino.ui.sharing

import com.gabriele.pallino.data.sharing.SharingRefusal
import com.gabriele.pallino.data.sharing.SharingResult
import com.gabriele.pallino.ui.common.text

/** What to tell the user when sharing didn't happen; null when it did. */
fun SharingResult<*>.problem(): String? = when (this) {
    is SharingResult.Done -> null
    is SharingResult.Failed -> error.text()
    is SharingResult.Refused -> when (reason) {
        SharingRefusal.NotALink -> "That isn't the link of an invitation"
        SharingRefusal.Gone -> "The invitation was used, revoked or is past its seven days: ask for a new one"
        SharingRefusal.NotFound -> "There's no such invitation on this server"
        SharingRefusal.AlreadyMember -> "You are in this space already"
        SharingRefusal.Full -> "The space is full: 50 people, or 20 invitations waiting"
        SharingRefusal.NotOwner -> "Only the owner of the space can do this"
        SharingRefusal.NotOnAccount -> "The space reaches your account at the next sync: try again in a moment"
        SharingRefusal.NotAvailable -> "This server doesn't share spaces"
    }
}
