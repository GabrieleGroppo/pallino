// Package cloud defines the API-independent space contract. Its types carry no
// JSON: the HTTP DTOs are in internal/httpapi.
package cloud

import (
	"errors"
	"time"
)

var (
	ErrUnauthorized = errors.New("unauthorized")
	ErrForbidden    = errors.New("forbidden")
	ErrNotFound     = errors.New("not_found")
	ErrConflict     = errors.New("conflict")
	ErrInvalid      = errors.New("invalid_input")
)

// ResetRequired says the client's cursor or bases belong to another history of the account: a database restored
// from a backup, or revisions the server never issued. Epoch is the one to start again with.
type ResetRequired struct{ Epoch string }

func (ResetRequired) Error() string { return "reset_required" }

type Principal struct {
	UserID    string
	SessionID string
	Expires   time.Time
}
type Tokens struct {
	AccessToken      string
	RefreshToken     string
	TokenType        string
	ExpiresAt        time.Time
	RefreshExpiresAt time.Time
}

// Space is always read through the caller's membership. Only the owner role
// exists for now; role and membership ID are kept for future sharing.
type Space struct {
	ID           string
	Name         string
	Palette      int
	Prompt       string
	Version      int64
	Role         string
	MembershipID string
	// UpdatedAt is when name, palette or prompt last changed: synchronization
	// keeps the latest change.
	UpdatedAt time.Time
}

// SpaceState is a client's copy of a space, sent to synchronize it.
type SpaceState struct {
	ID        string
	Name      string
	Palette   int
	Prompt    string
	UpdatedAt time.Time
}

// Tombstone records that a space was deleted, so that devices still holding
// it learn about the deletion instead of uploading it again.
type Tombstone struct {
	ID        string
	DeletedAt time.Time
}

// SyncResult is the account's state after a synchronization: live spaces,
// tombstones and the IDs that belong to another account.
type SyncResult struct {
	Revision int64
	Spaces   []Space
	Deleted  []Tombstone
	Rejected []string
}

// Command is an internal command, never decoded directly from an HTTP request.
type Command struct {
	Op, SpaceID  string
	Name, Prompt string
	Palette      int
	Version      int64
	// Spaces and Deleted are the client's state for spaces.sync.
	Since int64
	// Epoch is the history the client's cursor belongs to; empty when it has none yet.
	Epoch          string
	Projects       []ProjectState
	ProjectDeleted []ProjectDeletion
	SyncSpaces     bool
	DeviceToken    string
	Spaces         []SpaceState
	Deleted        []Tombstone
}

// Project revisions are server cursors; timestamps decide only concurrent edits.
type ProjectState struct {
	ID, SpaceID, Name string
	UpdatedAt         time.Time
	BaseRevision      int64
}
type ProjectDeletion struct {
	ID           string
	DeletedAt    time.Time
	BaseRevision int64
}
type Project struct {
	ID, SpaceID, Name string
	UpdatedAt         time.Time
	Revision          int64
}
type ContentDeletion struct {
	ID        string
	DeletedAt time.Time
	Revision  int64
}

// Each attempted write has an outcome, even when it falls outside the pull page. Reason says which field made a
// record invalid.
type SyncOutcome struct {
	ID, Code string
	Reason   string
	Project  *Project
	Deleted  *ContentDeletion
}
type SyncDelta struct {
	Epoch               string
	Revision, NextSince int64
	More                bool
	Projects            []Project
	Deleted             []ContentDeletion
	Outcomes            []SyncOutcome
	Spaces              SyncResult
}
