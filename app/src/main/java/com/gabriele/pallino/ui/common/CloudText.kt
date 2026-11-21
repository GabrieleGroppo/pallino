package com.gabriele.pallino.ui.common

import com.gabriele.pallino.data.account.CloudError

/** What to tell the user when Pallino Cloud says no. */
fun CloudError.text(): String = when (this) {
    CloudError.WrongCredentials -> "Wrong email or password"
    CloudError.EmailTaken -> "There is already an account with this email"
    CloudError.SessionEnded -> "The session has ended: sign in again"
    CloudError.TooManyAttempts -> "Too many attempts: try again in a minute"
    CloudError.Unreachable -> "The server can't be reached"
    CloudError.ResetRequired -> "The server was restored: syncing again from the start"
    is CloudError.Rejected -> message.replaceFirstChar { it.uppercase() }
}
