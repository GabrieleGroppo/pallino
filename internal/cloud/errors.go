// Package cloud is the domain of Pallino Cloud: what a space, a member, a project, a note and a task are, what a
// synchronization asks and answers, and the rules that need no database. Its types carry no JSON and no SQL: the
// HTTP contract is in internal/httpapi, the storage in internal/postgres.
package cloud

import "errors"

// What an operation can refuse with. internal/httpapi turns each into a status and a code (respond.go).
var (
	ErrUnauthorized = errors.New("unauthorized")
	ErrForbidden    = errors.New("forbidden")
	ErrNotFound     = errors.New("not_found")
	ErrConflict     = errors.New("conflict")
	ErrInvalid      = errors.New("invalid_input")

	// ErrGone: an invitation that expired, was used or was revoked.
	ErrGone = errors.New("gone")
	// ErrAlreadyMember: accepting an invitation to a space the account is already in. The invitation stays usable.
	ErrAlreadyMember = errors.New("already_member")
	// ErrSpaceFull: the space has Limits.SpaceMembers members, or Limits.SpaceInvitations pending invitations.
	ErrSpaceFull = errors.New("space_full")

	// Blobs.
	ErrTooLarge         = errors.New("blob_too_large")
	ErrQuota            = errors.New("quota_exceeded")
	ErrHashMismatch     = errors.New("hash_mismatch")
	ErrUnsupportedMedia = errors.New("unsupported_media_type")
	// ErrDisabled: a feature this server is not configured for (blobs without BLOB_DIR).
	ErrDisabled = errors.New("disabled")

	// ErrNotImplemented marks what the skeleton declares and nobody has written yet. No route may answer with it
	// once its phase is done (docs/IMPLEMENTING.md).
	ErrNotImplemented = errors.New("not_implemented")
)

// ResetRequired says the client's cursor or bases belong to another history of the account: a database restored
// from a backup, or revisions the server never issued. Epoch is the one to start again with.
type ResetRequired struct{ Epoch string }

func (ResetRequired) Error() string { return "reset_required" }

// todo is what an unwritten pure function panics with: it is never reached while its callers are stubs too.
const todo = "not implemented: see docs/IMPLEMENTING.md"
