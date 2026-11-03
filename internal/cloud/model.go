// Package cloud defines the API-independent space contract.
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
	ID           string `json:"id"`
	Name         string `json:"name"`
	Palette      int    `json:"palette"`
	Prompt       string `json:"prompt"`
	Version      int64  `json:"version"`
	Role         string `json:"role"`
	MembershipID string `json:"membership_id"`
}

// Command is an internal command, never decoded directly from an HTTP request.
type Command struct {
	Op, SpaceID  string
	Name, Prompt string
	Palette      int
	Version      int64
}
