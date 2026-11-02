// Package cloud defines the API-independent collaboration contract.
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
	ErrExpired      = errors.New("expired")
	ErrLimited      = errors.New("rate_limited")
)

type Principal struct {
	UserID       string    `json:"user_id,omitempty"`
	MembershipID string    `json:"membership_id,omitempty"`
	SessionID    string    `json:"-"`
	Expires      time.Time `json:"-"`
}
type Tokens struct {
	AccessToken      string    `json:"access_token"`
	RefreshToken     string    `json:"refresh_token"`
	TokenType        string    `json:"token_type"`
	ExpiresAt        time.Time `json:"expires_at"`
	RefreshExpiresAt time.Time `json:"refresh_expires_at"`
}
type Space struct {
	ID           string `json:"id"`
	Name         string `json:"name"`
	Palette      int    `json:"palette"`
	Prompt       string `json:"prompt"`
	Version      int64  `json:"version"`
	Role         string `json:"role"`
	MembershipID string `json:"membership_id"`
}
type Member struct {
	ID     string  `json:"id"`
	UserID *string `json:"user_id,omitempty"`
	Name   string  `json:"name"`
	Role   string  `json:"role"`
}
type Invitation struct {
	ID                   string    `json:"id"`
	ExpiresAt            time.Time `json:"expires_at"`
	Active               bool      `json:"active"`
	RecoveryMembershipID *string   `json:"recovery_membership_id,omitempty"`
	Link                 string    `json:"link,omitempty"`
}
type Pairing struct {
	ID           string     `json:"id"`
	Name         string     `json:"name"`
	Code         string     `json:"code"`
	Status       string     `json:"status"`
	ExpiresAt    time.Time  `json:"expires_at"`
	ClaimUntil   *time.Time `json:"claim_until,omitempty"`
	Username     *string    `json:"username,omitempty"`
	MembershipID *string    `json:"membership_id,omitempty"`
}

// Command is an internal command, never decoded directly from an HTTP request.
type Command struct {
	Op, SpaceID, ID       string
	Name, Prompt          string
	Palette               int
	Version               int64
	Secret, RequestSecret string
	PublicURL             string
	RecoveryID            string
}
