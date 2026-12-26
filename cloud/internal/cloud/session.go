package cloud

import "time"

// Principal is who a valid access token speaks for.
type Principal struct {
	UserID    string
	SessionID string
	Expires   time.Time
}

// Tokens are what login and refresh hand out.
type Tokens struct {
	AccessToken      string
	RefreshToken     string
	TokenType        string
	ExpiresAt        time.Time
	RefreshExpiresAt time.Time
}
