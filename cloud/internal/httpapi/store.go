package httpapi

import (
	"context"
	"time"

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

// KeyStore: the API keys of an account (keys.go), managed with a session. The handler has checked the password
// where one is asked for, and passes the hash it checked against: the store refuses with auth.ErrInvalidCredentials
// when the password changed meanwhile.
type KeyStore interface {
	// CreateAPIKey makes a key whose secret has secretDigest, with k's name, expiry and grants, and returns it as
	// APIKeys lists it. ErrTooManyKeys at l.AccountKeys keys; ErrNotFound for a granted space the account is not
	// in; cloud.InvalidField "expires_at" for an expiry that is not in the future.
	CreateAPIKey(ctx context.Context, token []byte, passwordHash string, k cloud.APIKey, secretDigest []byte, l cloud.Limits) (cloud.APIKey, error)
	// APIKeys lists the account's keys, newest first, without secrets.
	APIKeys(ctx context.Context, token []byte) ([]cloud.APIKey, error)
	// UpdateAPIKey renames a key (name not nil) and replaces its grants (grants not nil, which asks for the
	// password). ErrNotFound for a key of another account, or unknown.
	UpdateAPIKey(ctx context.Context, token []byte, passwordHash, id string, name *string, grants *[]cloud.KeyGrant) (cloud.APIKey, error)
	// RevokeAPIKey deletes a key: its next request is 401. ErrNotFound for a key of another account, or unknown.
	RevokeAPIKey(ctx context.Context, token []byte, id string) error
}

// AgentStore: what an API key does with the content of the spaces it reaches (agent.go). Every method takes the
// SHA-256 of the key's secret instead of a session's token, and checks the key, its grants and the account's
// memberships inside the transaction of what it does. ErrNotFound for a space the key does not reach and for a
// record it may not read; ErrForbidden for an action its grant lacks; ErrConflict for a change made from a
// revision (not 0) the record no longer has; cloud.InvalidField for a value the record can't take. l are the
// limits the server enforces.
type AgentStore interface {
	KeySpaces(ctx context.Context, key []byte) ([]cloud.ReachedSpace, error)

	KeyProjects(ctx context.Context, key []byte, space string) ([]cloud.Project, error)
	// KeyCreateProject: ErrNameTaken when the space has a project with that name.
	KeyCreateProject(ctx context.Context, key []byte, space, name string, icon *string, l cloud.Limits) (cloud.Project, error)
	// KeyRenameProject: name, icon or both; nil keeps what the project has.
	KeyRenameProject(ctx context.Context, key []byte, id string, name, icon *string, revision int64, l cloud.Limits) (cloud.Project, error)
	KeyDeleteProject(ctx context.Context, key []byte, id string, l cloud.Limits) error

	// KeyNotes lists one page of notes without their bodies; more says whether another follows.
	KeyNotes(ctx context.Context, key []byte, q cloud.NoteQuery) (notes []cloud.Note, more bool, err error)
	// KeyNote returns one note with its text.
	KeyNote(ctx context.Context, key []byte, id string) (cloud.Note, error)
	KeyCreateNote(ctx context.Context, key []byte, space string, c cloud.NoteChange, l cloud.Limits) (cloud.Note, error)
	KeyChangeNote(ctx context.Context, key []byte, id string, c cloud.NoteChange, revision int64, l cloud.Limits) (cloud.Note, error)
	KeyDeleteNote(ctx context.Context, key []byte, id string, l cloud.Limits) error

	KeyTasks(ctx context.Context, key []byte, q cloud.TaskQuery) (tasks []cloud.Task, more bool, err error)
	KeyTask(ctx context.Context, key []byte, id string) (cloud.Task, error)
	// KeyCreateTask and KeyChangeTask take the caller's day (zero: the database's, in UTC), which a recurring task
	// is completed and scheduled on.
	KeyCreateTask(ctx context.Context, key []byte, space string, c cloud.TaskChange, today time.Time, l cloud.Limits) (cloud.Task, error)
	KeyChangeTask(ctx context.Context, key []byte, id string, c cloud.TaskChange, revision int64, today time.Time, l cloud.Limits) (cloud.Task, error)
	KeyDeleteTask(ctx context.Context, key []byte, id string, l cloud.Limits) error
}
