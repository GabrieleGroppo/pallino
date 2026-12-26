package config

import (
	"testing"

	"github.com/GabrieleGroppo/pallino-cloud/internal/mail"
)

func TestLoad(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("HTTP_ADDR", "")
	t.Setenv("BLOB_DIR", "")
	c, err := Load()
	if err != nil || c.Address != ":8080" || c.BlobDir != "" {
		t.Fatalf("unexpected config: %+v %v", c, err)
	}
	// Images are kept only with a directory for them.
	t.Setenv("BLOB_DIR", "/var/lib/pallino/blobs")
	if c, err = Load(); err != nil || c.BlobDir != "/var/lib/pallino/blobs" {
		t.Fatalf("BLOB_DIR not read: %+v %v", c, err)
	}
	t.Setenv("HTTP_ADDR", "invalid")
	if _, err := Load(); err == nil {
		t.Fatal("accepted invalid address")
	}
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("DATABASE_URL", "")
	if _, err := Load(); err == nil {
		t.Fatal("accepted missing database URL")
	}
}

func TestDirectDatabaseAndRegistrationConfig(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("DIRECT_DATABASE_URL", "")
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("REGISTRATION_MODE", "open")
	c, err := Load()
	if err != nil || c.RegistrationDisabled {
		t.Fatalf("registration not open by default: %+v %v", c, err)
	}
	t.Setenv("REGISTRATION_MODE", "disabled")
	c, err = Load()
	if err != nil || !c.RegistrationDisabled || c.DirectDatabaseURL != c.DatabaseURL {
		t.Fatalf("bad configuration: %+v %v", c, err)
	}
	t.Setenv("DIRECT_DATABASE_URL", "postgres://direct/pallino")
	c, err = Load()
	if err != nil || c.DirectDatabaseURL != "postgres://direct/pallino" {
		t.Fatal("direct DSN ignored")
	}
	t.Setenv("REGISTRATION_MODE", "invalid")
	if _, err = Load(); err == nil {
		t.Fatal("accepted invalid registration mode")
	}
}

// PUBLIC_URL is the origin of invitation links: http or https, a host, nothing after it.
func TestPublicURL(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("PUBLIC_URL", "")
	if c, err := Load(); err != nil || c.PublicURL != "http://localhost:8080" {
		t.Fatalf("default origin: %q %v", c.PublicURL, err)
	}
	for _, ok := range []string{"https://cloud.example.org", "http://192.168.1.10:8080", "https://[::1]:8443"} {
		t.Setenv("PUBLIC_URL", ok)
		if c, err := Load(); err != nil || c.PublicURL != ok {
			t.Errorf("%q refused: %q %v", ok, c.PublicURL, err)
		}
	}
	for _, bad := range []string{"cloud.example.org", "ftp://cloud.example.org", "https://", "https://cloud.example.org/",
		"https://cloud.example.org/pallino", "https://cloud.example.org?x=1", "https://cloud.example.org#x", "https://user@cloud.example.org",
		"https://cloud.example.org?", " https://cloud.example.org", "https:cloud.example.org"} {
		t.Setenv("PUBLIC_URL", bad)
		if _, err := Load(); err == nil {
			t.Errorf("%q accepted", bad)
		}
	}
}

// The web app is served only with a build to serve.
func TestWebDir(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("WEB_DIR", "")
	if c, err := Load(); err != nil || c.WebDir != "" {
		t.Fatalf("web app without WEB_DIR: %+v %v", c, err)
	}
	t.Setenv("WEB_DIR", "/srv/pallino-web")
	if c, err := Load(); err != nil || c.WebDir != "/srv/pallino-web" {
		t.Fatalf("WEB_DIR not read: %+v %v", c, err)
	}
}

// Mail is off without a host; with one, what is missing or contradictory stops the server at start, not at the first
// forgotten password.
func TestMail(t *testing.T) {
	names := []string{"SMTP_HOST", "SMTP_PORT", "SMTP_USERNAME", "SMTP_PASSWORD", "SMTP_SECURITY", "MAIL_FROM"}
	load := func(values ...string) (Config, error) {
		t.Helper()
		t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
		for i, name := range names {
			t.Setenv(name, values[i])
		}
		return Load()
	}
	const from = "Pallino <no-reply@example.com>"
	if c, err := load("", "", "", "", "", from); err != nil || c.Mail != (mail.Config{}) {
		t.Fatalf("mail without a host: %+v %v", c.Mail, err)
	}
	for _, tc := range []struct {
		port, security, wantPort string
		want                     mail.Security
	}{{"", "", "587", mail.StartTLS}, {"2525", "", "2525", mail.StartTLS}, {"465", "", "465", mail.TLS}, {"2465", "", "2465", mail.TLS}, {"1025", "off", "1025", mail.Off}, {"2525", "tls", "2525", mail.TLS}} {
		c, err := load("smtp.example.com", tc.port, "", "", tc.security, from)
		if err != nil || c.Mail.Host != "smtp.example.com" || c.Mail.Port != tc.wantPort || c.Mail.Security != tc.want || c.Mail.From != from {
			t.Errorf("%+v: %+v %v", tc, c.Mail, err)
		}
	}
	for _, bad := range [][]string{
		{"smtp.example.com", "", "", "", "", ""},
		{"smtp.example.com", "smtp", "", "", "", from},
		{"smtp.example.com", "0", "", "", "", from},
		{"smtp.example.com", "70000", "", "", "", from},
		{"smtp.example.com", "", "user", "", "", from},
		{"smtp.example.com", "", "", "secret", "", from},
		{"smtp.example.com", "", "", "", "ssl", from},
	} {
		if _, err := load(bad...); err == nil {
			t.Errorf("%q accepted", bad)
		}
	}
}
