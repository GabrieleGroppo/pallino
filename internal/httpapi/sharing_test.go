package httpapi_test

import "testing"

// Phase 2: sharing. Invitations, members, roles, spaces that go away for one account, and content seen by
// everyone in a space. With projects alone it is already provable from two accounts.
//
// "The owner" made the space; "a member" joined it by invitation; "an outsider" is an account that is not in it.
// f.shared("owner", "member") gives a space with both in it.

// ---- invitations

// An invitation is made by the owner, previewed and accepted by another account, once.
//
// The owner creates an invitation for its space.
//   - 201 with id, link and expires_at 7 days from now (within a minute). The link is
//     "https://pallino.test/invite#" followed by 43 base64url characters.
//   - The owner's list shows it "pending", accepted_by and accepted_at null. Nothing in the list holds the secret.
//   - Another account previews the secret: the space's id, name and palette, the owner's username and name in
//     the space, members = 1, expires_at, server = "https://pallino.test".
//   - It accepts with name "Anna": 200 with the space, role "member", its own membership_id, owner = the owner's
//     username, members = the owner first and then Anna.
//   - The list now shows it "accepted", with that account's username and the time.
//   - A third account previewing or accepting the same secret gets 410 gone.
func TestInvitationIsMadePreviewedAndAcceptedOnce(t *testing.T) { phase(t, 2) }

// The server keeps the digest of a secret, never the secret.
//
// After creating an invitation, no column of space_invitations holds the secret's text or its 32 decoded bytes;
// the digest column is the SHA-256 that auth.TokenHash gives for the secret.
func TestInvitationSecretIsNotStored(t *testing.T) { phase(t, 2) }

// Who can't do what with invitations.
//
//   - Creating, listing or revoking for a space one is not in: 404 not_found, as for a space that does not exist.
//   - The same three by a member who is not the owner: 403 forbidden.
//   - Preview and accept without a token: 401. With a token that is not 43 base64url characters: 400 invalid_input.
//   - A secret nobody issued: 404 not_found.
//   - An invitation whose expires_at is in the past (set in the database): 410 gone, and "expired" in the list.
//   - A revoked one: revoke answers 204; then preview and accept are 410, the list says "revoked", and revoking it
//     again, or revoking one that was accepted, is 404.
//   - Accepting an invitation to a space one is already in, the owner included: 409 already_member, and the
//     invitation is still "pending".
//   - Accepting with a name of 101 characters or with a line break: 400 invalid_input. With no name, or an empty
//     one, the name in the space is the account's username.
func TestInvitationRefusals(t *testing.T) { phase(t, 2) }

// The limits of sharing.
//
//   - With Limits.SpaceInvitations = 2: the third pending invitation is 409 space_full. Revoking one, or one being
//     accepted or expiring, makes room.
//   - With Limits.SpaceMembers = 2 (the owner and one member): a second account accepting is 409 space_full and
//     its invitation stays "pending"; after the member leaves, it can accept.
func TestSharingLimits(t *testing.T) { phase(t, 2) }

// ---- members

// The members of a space, for who is in it.
//
// A space with the owner and two members who joined one after the other.
//   - GET members by any of the three: the owner first, then the members by joining time; each with id (its
//     membership), user_id, username, name, role, joined_at.
//   - By an outsider, and for a space that does not exist: 404.
func TestMembersAreListedForMembers(t *testing.T) { phase(t, 2) }

// A member's name in the space.
//
//   - A member renames itself: 204, and every member's snapshot shows the new name; every member's head moved.
//   - The owner renames a member: 204.
//   - A member renames another member, or the owner: 403.
//   - An empty name, 101 characters, a line break: 400. A membership of another space, or an unknown one: 404.
//   - The same name again: 204 and nobody's head moves.
func TestMemberName(t *testing.T) { phase(t, 2) }

// A member leaves: the space is gone for it, and only for it.
//
// A shared space with a project the member created. The member deletes its own membership: 204.
//   - The member's next round: the space is not in spaces.spaces and is in spaces.deleted with reason "left".
//     GET of the space is 404 for it. A project it sends into the space gets "invalid_space".
//   - The owner's next round: the space is there, its members are the owner alone, the project the member created
//     is still there, and the owner's head moved.
//   - The member's stream of events (GET /v1/events) gets a `changed` for it, though it is no longer in the space.
func TestMemberLeaves(t *testing.T) { phase(t, 2) }

// The owner removes a member: the same, with another reason.
//
// The owner deletes the member's membership: 204. The member's snapshot has the space in `deleted` with reason
// "removed"; everything else is as when a member leaves.
func TestOwnerRemovesAMember(t *testing.T) { phase(t, 2) }

// The owner stays, and members don't remove one another.
//
//   - The owner deleting its own membership: 403 forbidden. The space and its members are as before.
//   - A member deleting the owner's membership, or another member's: 403.
//   - A membership of another space, an unknown one, an outsider asking: 404.
func TestOwnerStaysAndMembersDontRemoveOthers(t *testing.T) { phase(t, 2) }

// Who comes back receives the space again, whole.
//
// A member pulls the shared space (3 projects), leaves, and its cursor is at its head. It accepts a new
// invitation.
//   - Its snapshot has the space again, with a NEW membership_id, and no longer has it in `deleted`.
//   - Its round from its cursor delivers the 3 projects again, though none of them changed.
func TestRejoiningBringsTheSpaceBack(t *testing.T) { phase(t, 2) }

// ---- roles

// A member changes the content of a space, not the space.
//
//   - PATCH and DELETE of the space by a member: 403. Name, palette, prompt and version are unchanged.
//   - The member sends the space in `spaces` of POST /v1/sync with another name and a later time: 200, the answer's
//     snapshot has the server's name, the ID is NOT in `rejected` (that would tell the device to give its copy a
//     new ID), and the owner's head does not move.
//   - The member sends it in `deleted_spaces`: the space is still in the snapshot and not in `rejected`.
//   - The same two through POST /v1/spaces/sync behave the same.
//   - The owner doing each of these changes the space, for the member too.
func TestMemberCannotChangeOrDeleteTheSpace(t *testing.T) { phase(t, 2) }

// The owner deletes a shared space: it is gone for everyone, with what was in it.
//
// A shared space with two projects. The owner deletes it (DELETE, and in another run through deleted_spaces).
//   - Every member's snapshot has it in `deleted` with reason "deleted" and the same deleted_at; none has it in
//     `spaces`.
//   - A member's round from its cursor has the two projects in `deleted`, kind "project", space_id the space.
//   - A project a member then sends into the space gets "invalid_space".
//   - Its pending invitations are gone: previewing one is 404.
func TestOwnerDeletesASharedSpace(t *testing.T) { phase(t, 2) }

// Deleting an account ends the spaces it owns and takes it out of the others, and tells who remains.
//
//   - The owner of a shared space deletes its account: for every member it is as if the owner had deleted the
//     space (reason "deleted", the content's deletions, a `changed` event).
//   - A member deletes its account: the owner's snapshot no longer lists it, the owner's head moved, and the
//     projects that member created are still in the space.
//   - TestDeleteAccount still holds: no table keeps a row of the deleted account. Its list of tables gains
//     space_invitations (and, with their phases, notes, note_versions, tasks, blobs).
func TestDeletingAnAccountTellsTheOthers(t *testing.T) { phase(t, 2) }

// ---- content seen by everyone in the space

// Whoever enters a space receives all of it, and nobody else receives it again.
//
// The owner has a space with 3 projects, written before the member's account made any change. The member has a
// space of its own with projects, and its cursor at its head, which is HIGHER than the revisions of the owner's
// 3 projects. The member joins.
//   - The member's round from its cursor delivers the 3 projects, with their revisions unchanged.
//   - The owner's round from its cursor delivers none of them.
//   - The member's round from its new cursor delivers nothing.
func TestJoiningBringsTheWholeSpace(t *testing.T) { phase(t, 2) }

// What one member writes, every member receives; an outsider receives nothing and can do nothing.
//
// A shared space and an outsider.
//   - The member creates a project: "settled". The owner's round delivers it, and the owner's head moved.
//   - The owner renames it from the revision it received: the member's round delivers the new name.
//   - The outsider's round delivers nothing, and its head never moved.
//   - The outsider sends a project into the space: "invalid_space", with no record.
//   - The outsider sends a project with the ID of the members' project into a space of its own: "foreign_id", with
//     no record, and the members' project is untouched.
func TestMembersSeeEachOthersProjects(t *testing.T) { phase(t, 2) }

// Two members creating a project by the same name end with one.
//
// The owner creates "Trip"; the member, who has not pulled it, creates "trip" with another ID.
//   - The member's outcome is "joined" and carries the owner's project. Sending it again gives the same.
//   - Both rounds show one project.
func TestSameNameProjectsOfTwoMembersJoin(t *testing.T) { phase(t, 2) }

// The snapshot says who owns each space and who is in it.
//
// A shared space where the member renamed itself "Anna".
//   - In both accounts' snapshot (POST /v1/sync, and GET /v1/spaces) the space has owner = the owner's username
//     and members = [{owner's membership, its name, "owner"}, {member's membership, "Anna", "member"}].
//   - role and membership_id are the caller's own: they differ between the two accounts.
//   - A space nobody else is in has one member: its owner.
func TestSnapshotNamesOwnerAndMembers(t *testing.T) { phase(t, 2) }

// The stream of events reaches every member, and nobody else.
//
// The owner, a member and an outsider each hold GET /v1/events open, and each has read its first event.
//   - The owner creates a project in the shared space: the owner and the member each receive `changed` with their
//     own new head; the outsider receives nothing but heartbeats.
//   - The member accepting the invitation, renaming itself, leaving: each reaches the owner.
//   - With two instances of the server on one database, a write on one reaches the member's stream on the other.
func TestEventsReachEveryMember(t *testing.T) { phase(t, 2) }

// The same space through the routes that predate sharing.
//
//   - GET /v1/spaces and POST /v1/spaces/sync list, for a member, the shared space with role "member".
//   - A space ID of a space the caller is not in is still `rejected` in both syncs: nothing about it is revealed.
//   - A space tombstone with reason "left" or "removed" is not sent back by a device as a deletion; if it is, it
//     is ignored like any deletion by a non-owner.
func TestSpaceRoutesKnowSharedSpaces(t *testing.T) { phase(t, 2) }
