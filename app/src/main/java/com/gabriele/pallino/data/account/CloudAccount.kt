package com.gabriele.pallino.data.account

/** The user as Pallino Cloud knows them. */
data class CloudProfile(val email: String, val firstName: String, val lastName: String, val id: String = "")

/** This phone's connection to Pallino Cloud. */
sealed interface CloudAccount {
    data object SignedOut : CloudAccount

    /** [profile] is the server's as last seen: what the profile on the phone was last in step with. */
    data class SignedIn(val server: String, val profile: CloudProfile) : CloudAccount

    /**
     * The session has ended: 90 days without renewing it, a password changed or a sign-out elsewhere. Signing in again
     * resumes the sync; nothing on the phone was touched.
     */
    data class Expired(val server: String, val email: String) : CloudAccount
}

/** Why a call to Pallino Cloud didn't work. */
sealed interface CloudError {
    data object WrongCredentials : CloudError
    data object EmailTaken : CloudError
    data object SessionEnded : CloudError
    data object TooManyAttempts : CloudError
    /**
     * The account's history isn't the one this phone was in step with (its server was restored from a backup): the
     * sync starts again from the beginning, and nothing on the phone is touched.
     */
    data object ResetRequired : CloudError
    /** No answer: no network, a wrong address, or the server is down. */
    data object Unreachable : CloudError
    /** The server refused what was sent, or failed: [message] is its own. */
    data class Rejected(val message: String) : CloudError
}

/** What a call to Pallino Cloud gave back. */
sealed interface CloudResult<out T> {
    data class Ok<out T>(val value: T) : CloudResult<T>
    data class Failed(val error: CloudError) : CloudResult<Nothing>
}
