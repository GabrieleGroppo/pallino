package postgres

import (
	"context"
	"database/sql"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Sharing: invitations and members (httpapi.SharingStore). Phase 2, migrations 009 and 010.
//
// A membership is the only thing that gives access to a space: everything else in this package asks "is this
// account a member of this space?" through membership() in spaces.go, inside the transaction of what it is about
// to do. This file is the only one that adds and removes memberships, besides the creation and deletion of a space
// (spaces.go) and the deletion of an account (accounts.go).
//
// Every method here is a write through s.write (tx.go), except Invitations, PreviewInvitation and Members, which
// read through s.read. A write that changes who is in a space is a change of the space for everyone in it: it
// takes a revision and touches every member, the one who enters or leaves included (revisions.go), so that their
// devices are woken and the next round brings the new snapshot.

func (s *Store) CreateInvitation(ctx context.Context, token []byte, spaceID string, secretDigest []byte) (cloud.Invitation, error) {
	return cloud.Invitation{}, cloud.ErrNotImplemented
}

func (s *Store) Invitations(ctx context.Context, token []byte, spaceID string) ([]cloud.Invitation, error) {
	return nil, cloud.ErrNotImplemented
}

func (s *Store) RevokeInvitation(ctx context.Context, token []byte, spaceID, invitationID string) error {
	return cloud.ErrNotImplemented
}

// PreviewInvitation and AcceptInvitation find the invitation by the digest of its secret, and both tell apart, in
// this order: no such digest (ErrNotFound); revoked, accepted or past expires_at by the database's clock (ErrGone).
func (s *Store) PreviewInvitation(ctx context.Context, token []byte, secretDigest []byte) (cloud.InvitationPreview, error) {
	return cloud.InvitationPreview{}, cloud.ErrNotImplemented
}

// AcceptInvitation, in one transaction:
//  1. finds the invitation (as above), locking its row;
//  2. ErrAlreadyMember when the caller is in the space: the invitation is not used up;
//  3. ErrSpaceFull at Limits.SpaceMembers;
//  4. takes a revision; inserts the membership with role member, the given name (the username when empty) and that
//     revision: it is what makes the whole content of the space travel to the new member at their next round
//     (pull.go);
//  5. deletes the caller's tombstone of this space, if they had left or been removed before;
//  6. marks the invitation accepted by the caller, now;
//  7. touches every member.
func (s *Store) AcceptInvitation(ctx context.Context, token []byte, secretDigest []byte, name string) (cloud.Space, error) {
	return cloud.Space{}, cloud.ErrNotImplemented
}

func (s *Store) Members(ctx context.Context, token []byte, spaceID string) ([]cloud.Member, error) {
	return nil, cloud.ErrNotImplemented
}

// RenameMember: cloud.ActRenameSelf for one's own membership, the owner for anyone's; a membership of another
// space, or none, is ErrNotFound. The same name again changes nothing and takes no revision.
func (s *Store) RenameMember(ctx context.Context, token []byte, spaceID, memberID, name string) error {
	return cloud.ErrNotImplemented
}

// RemoveMember, in one transaction:
//  1. the caller's membership in the space (ErrNotFound without one) and the target's (ErrNotFound when it is not
//     of this space);
//  2. the target is the owner's: ErrForbidden, whoever asks;
//     the target is the caller's own: leaving, cloud.ActLeave;
//     otherwise: removing, cloud.ActRemoveMember (ErrForbidden for a member);
//  3. takes a revision; writes the target account's tombstone of the space, reason "left" or "removed", at the
//     database's now; deletes the membership;
//  4. touches the members that remain and the account that went.
//
// What that account wrote stays in the space.
func (s *Store) RemoveMember(ctx context.Context, token []byte, spaceID, memberID string) error {
	return cloud.ErrNotImplemented
}

// membersOf reads the members of a space for a snapshot or a list: owner first, then by created_at, then by ID.
func membersOf(ctx context.Context, tx *sql.Tx, spaceID string) ([]cloud.Member, error) {
	return nil, cloud.ErrNotImplemented
}

// leaveAll is called by DeleteUser (accounts.go) before the account's row goes, because the cascade that follows
// writes no tombstone and wakes nobody:
//   - every space the account owns is deleted as its owner would delete it (deleteSpace: tombstones for every
//     member with reason "deleted", tombstones of its content, members touched);
//   - every other space it is in loses it as if it had left, without a tombstone for an account that is going.
func leaveAll(ctx context.Context, tx *sql.Tx, userID string) error {
	return cloud.ErrNotImplemented
}
