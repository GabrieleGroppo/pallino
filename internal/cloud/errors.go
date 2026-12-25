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
	// ErrConflict: a space's version is past (PATCH /v1/spaces/{space}), or a key's change was made from a revision
	// the record no longer has.
	ErrConflict = errors.New("conflict")
	ErrInvalid  = errors.New("invalid_input")

	// ErrGone: an invitation that expired, was used or was revoked; a link for a new password that no longer works.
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

	// API keys.
	// ErrTooManyKeys: the account has Limits.AccountKeys keys already.
	ErrTooManyKeys = errors.New("too_many_keys")
	// ErrNameTaken: a project created or renamed by a key onto the name of another project of its space.
	ErrNameTaken = errors.New("name_taken")

	// ErrNotImplemented marks what the skeleton declares and nobody has written yet. No route may answer with it
	// once its phase is done (docs/IMPLEMENTING.md).
	ErrNotImplemented = errors.New("not_implemented")
)

// InvalidField is ErrInvalid naming the field at fault: a request of an API key (docs/API.md, "Chiavi API") says
// which field it refused, for a program to tell the person, or the model, what to fix.
type InvalidField struct{ Field string }

func (e InvalidField) Error() string        { return "invalid " + e.Field }
func (e InvalidField) Is(target error) bool { return target == ErrInvalid }

// ResetRequired says the client's cursor or bases belong to another history of the account: a database restored
// from a backup, or revisions the server never issued. Epoch is the one to start again with.
type ResetRequired struct{ Epoch string }

func (ResetRequired) Error() string { return "reset_required" }
