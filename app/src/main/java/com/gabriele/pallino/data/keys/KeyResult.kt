package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.account.CloudError

/** What an operation of [ApiKeyRepository] did. */
sealed interface KeyResult<out T> {
    data class Done<out T>(val value: T) : KeyResult<T>

    /** The account said no, for [reason]; nothing changed. */
    data class Refused(val reason: KeyRefusal) : KeyResult<Nothing>

    /** The account couldn't be asked, or failed: nothing changed. */
    data class Failed(val error: CloudError) : KeyResult<Nothing>
}

/** Why the account refused. */
enum class KeyRefusal {
    /** The password, asked again to make a key or change what it may do, is wrong. */
    WrongPassword,
    /** The account has as many keys as it may (expired ones count): one must be revoked first. */
    TooManyKeys,
    /** There is no such key on the account, or a space granted isn't the account's any more. */
    NotFound,
    /** A space granted hasn't reached the account yet (it will at the next sync). */
    NotOnAccount,
    /** The server has no API keys. */
    NotAvailable,
}
