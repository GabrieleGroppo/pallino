package com.gabriele.pallino.data.sharing

import com.gabriele.pallino.data.account.CloudError

/** What an operation of [SharingRepository] did. */
sealed interface SharingResult<out T> {
    data class Done<out T>(val value: T) : SharingResult<T>

    /** The account said no, for [reason]; nothing changed. */
    data class Refused(val reason: SharingRefusal) : SharingResult<Nothing>

    /** The account couldn't be asked, or failed: nothing changed. */
    data class Failed(val error: CloudError) : SharingResult<Nothing>
}

/** Why the account refused. */
enum class SharingRefusal {
    /** Not a link of an invitation. */
    NotALink,
    /** The invitation was used, revoked or is past its seven days. */
    Gone,
    /** There is no such invitation, space or member, or this account can't see it. */
    NotFound,
    /** This account is in the space already. */
    AlreadyMember,
    /** The space has as many members, or invitations waiting, as it can. */
    Full,
    /** Only the owner can do it. */
    NotOwner,
    /** The space hasn't reached the account yet (it will at the next sync). */
    NotOnAccount,
    /** The server doesn't share spaces. */
    NotAvailable,
}
