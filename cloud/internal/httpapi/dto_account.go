package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// DTOs of API v1: handlers decode requests into them and encode responses
// from them. The domain types of internal/cloud and internal/auth carry no
// JSON, so the HTTP contract and the stored model can change apart.

type registerRequest struct {
	Username  string `json:"username"`
	Email     string `json:"email"`
	FirstName string `json:"first_name"`
	LastName  string `json:"last_name"`
	Password  string `json:"password"`
}

// loginRequest names the account by username or by email, not both.
type loginRequest struct {
	Username string `json:"username"`
	Email    string `json:"email"`
	Password string `json:"password"`
}

// profileRequest changes only the fields it has.
type profileRequest struct {
	Username  *string `json:"username"`
	FirstName *string `json:"first_name"`
	LastName  *string `json:"last_name"`
}

type passwordRequest struct {
	Current string `json:"current_password"`
	New     string `json:"new_password"`
}

// forgotPasswordRequest names the account by username or by email, not both, as login does.
type forgotPasswordRequest struct {
	Username string `json:"username"`
	Email    string `json:"email"`
}

// resetPasswordRequest carries the secret of the link, what comes after its #.
type resetPasswordRequest struct {
	Token string `json:"token"`
	New   string `json:"new_password"`
}

// deleteAccountRequest confirms the deletion with the password.
type deleteAccountRequest struct {
	Password string `json:"password"`
}

type refreshRequest struct {
	Token string `json:"refresh_token"`
}

type userDTO struct {
	ID        string    `json:"id"`
	Username  string    `json:"username"`
	Email     string    `json:"email"`
	FirstName string    `json:"first_name"`
	LastName  string    `json:"last_name"`
	CreatedAt time.Time `json:"created_at"`
	UpdatedAt time.Time `json:"updated_at"`
}

// tokensDTO is what refresh returns; login adds the user.
type tokensDTO struct {
	AccessToken      string    `json:"access_token"`
	RefreshToken     string    `json:"refresh_token"`
	TokenType        string    `json:"token_type"`
	ExpiresAt        time.Time `json:"expires_at"`
	RefreshExpiresAt time.Time `json:"refresh_expires_at"`
}

type loginResponseDTO struct {
	tokensDTO
	User userDTO `json:"user"`
}

func userFrom(u auth.User) userDTO {
	return userDTO{u.ID, u.Username, u.Email, u.FirstName, u.LastName, u.CreatedAt.UTC(), u.UpdatedAt.UTC()}
}

func tokensFrom(t cloud.Tokens) tokensDTO {
	return tokensDTO{t.AccessToken, t.RefreshToken, t.TokenType, t.ExpiresAt.UTC(), t.RefreshExpiresAt.UTC()}
}
