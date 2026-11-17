package httpapi

import (
	"context"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// What each area of the API asks of storage. Every method takes the SHA-256 of the caller's access token and
// checks it, and the caller's membership, inside the same transaction as what it does: an operation in flight
// can't outlive a revoked session or a removed member. A method refuses with the errors of internal/cloud, which
// respond.go turns into the HTTP answer.

// SharingStore: invitations and members of a space (members.go).
type SharingStore interface {
	// CreateInvitation makes a pending invitation to the space, valid for l.InvitationLife, keeping only
	// secretDigest. Owner only (ErrForbidden); ErrNotFound when the caller is not a member; ErrSpaceFull at
	// l.SpaceInvitations pending ones. l are the limits the server enforces (Options.Limits).
	CreateInvitation(ctx context.Context, token []byte, spaceID string, secretDigest []byte, l cloud.Limits) (cloud.Invitation, error)
	// Invitations lists the invitations of the space, newest first: pending, used, revoked and expired. Owner only.
	Invitations(ctx context.Context, token []byte, spaceID string) ([]cloud.Invitation, error)
	// RevokeInvitation ends a pending invitation. Owner only. One already used, revoked or unknown is ErrNotFound.
	RevokeInvitation(ctx context.Context, token []byte, spaceID, invitationID string) error
	// PreviewInvitation says where an invitation leads. Any account. ErrNotFound for a secret nobody issued,
	// ErrGone for one expired, used or revoked.
	PreviewInvitation(ctx context.Context, token []byte, secretDigest []byte) (cloud.InvitationPreview, error)
	// AcceptInvitation makes the caller a member, uses the invitation up, and returns the space as the caller now
	// sees it. name is the caller's name in the space; empty means the username. ErrNotFound, ErrGone as for the
	// preview; ErrAlreadyMember (the invitation stays pending); ErrSpaceFull at l.SpaceMembers.
	AcceptInvitation(ctx context.Context, token []byte, secretDigest []byte, name string, l cloud.Limits) (cloud.Space, error)
	// Members lists the members of a space the caller is in, owner first, then by joining time.
	Members(ctx context.Context, token []byte, spaceID string) ([]cloud.Member, error)
	// RenameMember changes a member's name in the space: one's own, or anyone's for the owner.
	RenameMember(ctx context.Context, token []byte, spaceID, memberID, name string) error
	// RemoveMember takes a member out: the owner removes another member, a member leaves. The owner's own
	// membership can't be removed (ErrForbidden): the owner deletes the space.
	RemoveMember(ctx context.Context, token []byte, spaceID, memberID string) error
}

// ContentStore: the synchronization (sync.go).
type ContentStore interface {
	// Sync applies the client's writes and reads one page of what changed for it, in one transaction. Besides the
	// usual errors it refuses with cloud.ResetRequired.
	Sync(ctx context.Context, token []byte, r cloud.SyncRequest) (cloud.SyncDelta, error)
}

// VersionStore: the texts a note had (notes.go). A note the caller can't see is ErrNotFound, like one that does
// not exist.
type VersionStore interface {
	// NoteVersions lists a note's versions, newest first, without bodies.
	NoteVersions(ctx context.Context, token []byte, noteID string) ([]cloud.NoteVersion, error)
	// NoteVersion returns one version with its body.
	NoteVersion(ctx context.Context, token []byte, noteID, versionID string) (cloud.NoteVersion, error)
	// RestoreNoteVersion makes a version the note's text again, as a change made now by the caller, and returns
	// the note with its text. The text it replaces becomes a version. l are the limits the server enforces.
	RestoreNoteVersion(ctx context.Context, token []byte, noteID, versionID string, l cloud.Limits) (cloud.Note, error)
}

// BlobIndex: which space holds which image, and how much room it has (blobs.go). The files themselves are in a
// blob.Store.
type BlobIndex interface {
	// Blob returns an image the space holds. ErrNotFound when the caller is not a member, or the space does not
	// hold it.
	Blob(ctx context.Context, token []byte, spaceID, sha256 string) (cloud.BlobInfo, error)
	// BlobRoom is asked before reading an upload: held is true when the space already has the image, and nothing
	// has to be read. ErrNotFound when the caller is not a member; ErrQuota when bytes more would not fit in
	// l.SpaceBlobBytes. l are the limits the server enforces (Options.Limits).
	BlobRoom(ctx context.Context, token []byte, spaceID, sha256 string, bytes int64, l cloud.Limits) (held bool, err error)
	// AddBlob records that the space holds an image whose file is saved. It checks membership and room again:
	// between BlobRoom and here the member may have been removed, or the room taken. When it refuses, the file is
	// left to the hourly cleanup.
	AddBlob(ctx context.Context, token []byte, spaceID string, b cloud.BlobInfo, l cloud.Limits) error
}
