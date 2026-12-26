package auth

import (
	"strings"
	"testing"
)

func TestPasswordHash(t *testing.T) {
	password := "a long passphrase with spaces"
	a, b := HashPassword(password), HashPassword(password)
	if a == b || strings.Contains(a, password) {
		t.Fatal("missing random salt or leaked password")
	}
	if !VerifyPassword(a, password) || VerifyPassword(a, password+"!") {
		t.Fatal("incorrect password verification")
	}
	if VerifyPassword(a, " "+password) {
		t.Fatal("password must not be trimmed")
	}
	for _, malformed := range []string{"", "plaintext", strings.Replace(a, "v=19", "v=16", 1), strings.Replace(a, "m=65536", "m=4294967295", 1), a + "$extra", strings.Replace(a, "p=1", "p=0", 1)} {
		if VerifyPassword(malformed, password) {
			t.Fatal("accepted malformed hash")
		}
	}
}

func FuzzVerifyPassword(f *testing.F) {
	f.Add("$argon2id$v=19$m=1,t=1,p=0$invalid$invalid")
	f.Add("")
	f.Fuzz(func(t *testing.T, encoded string) { VerifyPassword(encoded, "password") })
}
