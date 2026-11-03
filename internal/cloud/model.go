// Package cloud defines the API-independent space contract. Spaces carry no
// JSON: their HTTP DTOs are in internal/httpapi.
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

type Principal struct {
	UserID    string    `json:"user_id,omitempty"`
	SessionID string    `json:"-"`
	Expires   time.Time `json:"-"`
}
type Tokens struct {
	AccessToken      string    `json:"access_token"`
	RefreshToken     string    `json:"refresh_token"`
	TokenType        string    `json:"token_type"`
	ExpiresAt        time.Time `json:"expires_at"`
	RefreshExpiresAt time.Time `json:"refresh_expires_at"`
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
	Spaces  []SpaceState
	Deleted []Tombstone
}
