package auth

import (
	"bytes"
	"strings"
	"testing"
)

func TestNormalizeProfile(t *testing.T) {
	email, first, last, err := NormalizeProfile("  ADA@Example.COM ", " Ada ", " Lovelace ")
	if err != nil || email != "ada@example.com" || first != "Ada" || last != "Lovelace" {
		t.Fatalf("unexpected profile: %q %q %q %v", email, first, last, err)
	}
	for _, email := range []string{"Ada <ada@example.com>", "broken", "a@example.com\nBcc:other@example.com"} {
		if _, _, _, err := NormalizeProfile(email, "Ada", "Lovelace"); err == nil {
			t.Errorf("accepted %q", email)
		}
	}
	if _, _, _, err := NormalizeProfile("a@example.com", " ", "Lovelace"); err == nil {
		t.Fatal("accepted blank first name")
	}
}

func TestPasswordPolicy(t *testing.T) {
	for _, password := range []string{"short", strings.Repeat("a", 1025)} {
		if ValidatePassword(password) == nil {
			t.Fatal("accepted invalid password")
		}
	}
	if err := ValidatePassword("a long passphrase with spaces"); err != nil {
		t.Fatal(err)
	}
}

func TestTokens(t *testing.T) {
	a, ah := NewToken()
	b, bh := NewToken()
	if len(a) != 43 || len(ah) != 32 || a == b || bytes.Equal(ah, bh) || !bytes.Equal(ah, TokenHash(a)) {
		t.Fatal("invalid token generation")
	}
}

func TestUsernames(t *testing.T) {
	for _, v := range []string{"ab", "a@b.com", "user-name", "name space", "àbc", "a.b", strings.Repeat("x", 41)} {
		if _, err := NormalizeUsername(v); err == nil {
			t.Fatalf("accepted %q", v)
		}
	}
	if got, err := NormalizeUsername(" User_123 "); err != nil || got != "user_123" {
		t.Fatalf("username: %q %v", got, err)
	}
}
