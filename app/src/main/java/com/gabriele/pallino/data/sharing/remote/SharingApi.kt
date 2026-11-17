package com.gabriele.pallino.data.sharing.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.sharing.Invitation
import com.gabriele.pallino.data.sharing.InvitationPreview
import com.gabriele.pallino.data.sharing.SharingResult

/**
 * The sharing routes of Pallino Cloud's API v1: invitations and members. [space] is the space's id on the account,
 * [secret] what follows `#` in an invitation's link. What the account refuses is an answer like any other
 * ([SharingResult.Refused]); [CloudResult.Failed] is for what keeps the question from being answered (no network, an
 * ended session), so that the session can renew itself as for every call. [HttpSharingApi] is the one that travels.
 */
internal interface SharingApi {
    suspend fun invite(server: String, token: String, space: String): CloudResult<SharingResult<Invitation>>
    suspend fun preview(server: String, token: String, secret: String): CloudResult<SharingResult<InvitationPreview>>
    suspend fun accept(server: String, token: String, secret: String, name: String): CloudResult<SharingResult<Unit>>
    suspend fun removeMember(server: String, token: String, space: String, member: String): CloudResult<SharingResult<Unit>>
    suspend fun renameMember(server: String, token: String, space: String, member: String, name: String): CloudResult<SharingResult<Unit>>
}
