package com.gabriele.pallino.data.sharing

import java.time.Instant

/** What this account is in a space on Pallino Cloud: its owner (who names it, invites, removes) or a member. */
enum class SpaceRole { Owner, Member }

/** Someone in a space: [id] is their membership there (what removing them takes), [name] their name in the space. */
data class SpaceMember(val id: String, val name: String, val role: SpaceRole)

/**
 * A space as Pallino Cloud shares it, as the account last said: this account's [role] and [membershipId], the
 * owner's username, and everyone in it, the owner first. [isShared] when someone else is in it too.
 */
data class SpaceSharing(val role: SpaceRole, val membershipId: String?, val owner: String?, val members: List<SpaceMember>) {
    val isShared: Boolean get() = members.size > 1
    val isOwner: Boolean get() = role == SpaceRole.Owner
}

/** An invitation just made: [link] works once, until [expiresAt], and can't be read again afterwards. */
data class Invitation(val link: String, val expiresAt: Instant)

/** Where an invitation leads, before accepting it: never who else is in the space, only how many. */
data class InvitationPreview(val spaceName: String, val ownerName: String, val members: Int, val expiresAt: Instant, val server: String)
