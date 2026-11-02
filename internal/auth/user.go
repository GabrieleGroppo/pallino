// Package auth defines account data and authentication primitives.
package auth

import (
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"errors"
	"net/mail"
	"strings"
	"time"
	"unicode/utf8"
)

var (
	ErrNotFound           = errors.New("not found")
	ErrEmailExists        = errors.New("email already registered")
	ErrInvalidCredentials = errors.New("invalid credentials")
)

type User struct {
	ID        string    `json:"id"`
	Email     string    `json:"email"`
	FirstName string    `json:"first_name"`
	LastName  string    `json:"last_name"`
	CreatedAt time.Time `json:"created_at"`
	UpdatedAt time.Time `json:"updated_at"`
}

type Account struct {
	User
	PasswordHash string `json:"-"`
}

// NormalizeProfile defines email uniqueness independently of client casing.
func NormalizeProfile(email, first, last string) (string, string, string, error) {
	email = strings.ToLower(strings.TrimSpace(email))
	address, err := mail.ParseAddress(email)
	if err != nil || address.Address != email || len(email) > 254 || !strings.Contains(email, "@") {
		return "", "", "", errors.New("invalid email")
	}
	first, last = strings.TrimSpace(first), strings.TrimSpace(last)
	for _, name := range []string{first, last} {
		if !utf8.ValidString(name) || utf8.RuneCountInString(name) < 1 || utf8.RuneCountInString(name) > 100 || strings.ContainsAny(name, "\x00\r\n") {
			return "", "", "", errors.New("first_name and last_name must contain 1–100 characters")
		}
	}
	return email, first, last, nil
}

func ValidatePassword(password string) error {
	if !utf8.ValidString(password) || utf8.RuneCountInString(password) < 15 || len(password) > 1024 {
		return errors.New("password must contain at least 15 characters and at most 1024 bytes")
	}
	return nil
}

// NewToken returns a 256-bit bearer secret and its database digest.
func NewToken() (string, []byte) {
	secret := make([]byte, 32)
	// crypto/rand.Read terminates the process if the OS entropy source fails.
	_, _ = rand.Read(secret)
	token := base64.RawURLEncoding.EncodeToString(secret)
	return token, TokenHash(token)
}

func TokenHash(token string) []byte {
	digest := sha256.Sum256([]byte(token))
	return digest[:]
}
