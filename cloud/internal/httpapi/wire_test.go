package httpapi_test

import "time"

// The contract as a client reads it: tests decode responses into their own
// types, not into the server's DTOs or domain types.
type spaceJSON struct {
	ID           string    `json:"id"`
	Name         string    `json:"name"`
	Palette      int       `json:"palette"`
	Prompt       string    `json:"prompt"`
	Version      int64     `json:"version"`
	Role         string    `json:"role"`
	MembershipID string    `json:"membership_id"`
	UpdatedAt    time.Time `json:"updated_at"`
	Look         *lookJSON `json:"look"`
}

// lookJSON is the icon and colour a member chose for themselves, both ways.
type lookJSON struct {
	Palette   int       `json:"palette"`
	UpdatedAt time.Time `json:"updated_at"`
}
type syncSpaceJSON struct {
	ID        string    `json:"id"`
	Name      string    `json:"name"`
	Palette   int       `json:"palette"`
	Prompt    string    `json:"prompt"`
	UpdatedAt time.Time `json:"updated_at"`
	// Look is left out when nil: what a client from before looks sends.
	Look *lookJSON `json:"look,omitempty"`
}
type tombstoneJSON struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
}
type userJSON struct {
	ID        string    `json:"id"`
	Username  string    `json:"username"`
	Email     string    `json:"email"`
	FirstName string    `json:"first_name"`
	LastName  string    `json:"last_name"`
	CreatedAt time.Time `json:"created_at"`
	UpdatedAt time.Time `json:"updated_at"`
}
type tokensJSON struct {
	AccessToken      string    `json:"access_token"`
	RefreshToken     string    `json:"refresh_token"`
	TokenType        string    `json:"token_type"`
	ExpiresAt        time.Time `json:"expires_at"`
	RefreshExpiresAt time.Time `json:"refresh_expires_at"`
}
type syncJSON struct {
	Spaces   []spaceJSON     `json:"spaces"`
	Deleted  []tombstoneJSON `json:"deleted"`
	Rejected []string        `json:"rejected"`
}
