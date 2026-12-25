package httpapi_test

import (
	"context"
	"io"
	"log/slog"
	"net/http/httptest"
	"regexp"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/mail"
	"github.com/GabrieleGroppo/pallino-cloud/internal/recovery"
)

// outbox is the mail server of the tests: what was sent, as it is sent.
type outbox chan mail.Message

func (o outbox) Send(_ context.Context, m mail.Message) error { o <- m; return nil }

// next is the secret of the next link, and the address it went to.
func (o outbox) next(t *testing.T) (to, secret string) {
	t.Helper()
	select {
	case m := <-o:
		found := regexp.MustCompile(regexp.QuoteMeta(publicURL) + `/reset#([A-Za-z0-9_-]{43})\b`).FindStringSubmatch(m.Text)
		if found == nil {
			t.Fatalf("no link in %q", m.Text)
		}
		return m.To, found[1]
	case <-time.After(10 * time.Second):
		t.Fatal("no message")
		return "", ""
	}
}

// recoveryFixture is a server that sends mail to an outbox, one message at a time and in the order asked.
func recoveryFixture(t *testing.T) (*fixture, outbox) {
	t.Helper()
	store, quiet := testStore(t), slog.New(slog.NewTextHandler(io.Discard, nil))
	sent := make(outbox, 16)
	links := recovery.New(store, sent, publicURL, quiet)
	ctx, stop := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() { defer close(done); links.Run(ctx) }()
	t.Cleanup(func() { stop(); <-done })
	server := documented(t, httptest.NewServer(httpapi.NewWithOptions(store, quiet, httpapi.Options{PublicURL: publicURL, PasswordLinks: links})))
	t.Cleanup(server.Close)
	return &fixture{t, store, server}, sent
}

func (f *fixture) forgot(field, value string) {
	f.t.Helper()
	if body := f.call("POST", "/v1/auth/password/forgot", map[string]string{field: value}, "", 202); len(body) != 0 {
		f.t.Fatalf("the answer says something: %s", body)
	}
}

func (f *fixture) resetPassword(secret, password string, status int) string {
	f.t.Helper()
	body := f.call("POST", "/v1/auth/password/reset", map[string]string{"token": secret, "new_password": password}, "", status)
	if status == 204 {
		return ""
	}
	return parse[errorJSON](f.t, body).Error.Code
}

const chosenPassword = "a password chosen again"

// Who forgot the password asks with the email or the username, gets a link at the account's address, and chooses a
// new one with it, once.
//   - Every session ends, as when the password is changed; API keys stay.
//   - The link, and any other sent before, no longer works; a password that is refused does not use it up.
func TestForgottenPassword(t *testing.T) {
	f, sent := recoveryFixture(t)
	_, session := f.account("ada")
	_, other := f.account("grace")
	key := f.key(session.AccessToken)
	f.forgot("email", " ADA@Example.com ")
	to, first := sent.next(t)
	f.forgot("username", "Ada")
	again, second := sent.next(t)
	if to != "ada@example.com" || again != to || first == second {
		t.Fatalf("sent to %s and %s", to, again)
	}
	if code := f.resetPassword(first, "too short", 400); code != "invalid_input" {
		t.Fatalf("a short password: %s", code)
	}
	f.resetPassword(first, chosenPassword, 204)
	f.call("GET", "/v1/users/me", nil, session.AccessToken, 401)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": session.RefreshToken}, "", 401)
	f.call("GET", "/v1/users/me", nil, other.AccessToken, 200)
	f.call("GET", "/v1/agent/spaces", nil, key.Secret, 200)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "ada", "password": testPassword}, "", 401)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "ada", "password": chosenPassword}, "", 200)
	for _, spent := range []string{first, second} {
		if code := f.resetPassword(spent, "yet another password", 410); code != "gone" {
			t.Fatalf("a spent link: %s", code)
		}
	}
}

// Nobody can tell who has an account by asking, and what is not a request is refused.
func TestForgottenPasswordTellsNothing(t *testing.T) {
	f, sent := recoveryFixture(t)
	f.account("ada")
	f.forgot("email", "nobody@example.com")
	f.forgot("username", "nobody")
	f.forgot("username", "ada")
	if to, _ := sent.next(t); to != "ada@example.com" || len(sent) != 0 {
		t.Fatalf("a message to %s, and %d more", to, len(sent))
	}
	for _, body := range []map[string]string{{}, {"email": " "}, {"email": "ada@example.com", "username": "ada"}, {"username": "a\x00da"}} {
		f.denied("POST", "/v1/auth/password/forgot", body, "", 400, "invalid_input", "")
	}
	f.denied("POST", "/v1/auth/password/forgot", map[string]string{"name": "ada"}, "", 400, "invalid_json", "")
	unknown := "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
	if code := f.resetPassword(unknown, chosenPassword, 410); code != "gone" {
		t.Fatalf("a link nobody was sent: %s", code)
	}
	if code := f.resetPassword("not a secret", chosenPassword, 400); code != "invalid_input" {
		t.Fatalf("not a link: %s", code)
	}
}

// A link ends after an hour, and when the password changes meanwhile; three at most work at once, so nobody's inbox
// is filled from here. The server keeps the digest, and the hourly cleanup takes those past their end.
func TestPasswordLinksEnd(t *testing.T) {
	f, sent := recoveryFixture(t)
	user, session := f.account("ada")
	f.account("grace")
	var links []string
	for range 4 {
		f.forgot("username", "ada")
	}
	f.forgot("username", "grace")
	for range 3 {
		to, secret := sent.next(t)
		if to != "ada@example.com" {
			t.Fatalf("a message to %s", to)
		}
		links = append(links, secret)
	}
	if to, _ := sent.next(t); to != "grace@example.com" {
		t.Fatal("a fourth message for the same account")
	}
	var kept int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM password_resets WHERE user_id=$1 AND digest=sha256(convert_to($2,'UTF8')) AND expires_at-created_at=interval '1 hour'`, user.ID, links[0]).Scan(&kept); err != nil || kept != 1 {
		t.Fatalf("the digest of the link: %d %v", kept, err)
	}
	if _, err := f.store.DB.Exec(`UPDATE password_resets SET expires_at=now() WHERE digest=sha256(convert_to($1,'UTF8'))`, links[0]); err != nil {
		t.Fatal(err)
	}
	f.resetPassword(links[0], chosenPassword, 410)
	if err := f.store.PruneSessions(context.Background()); err != nil {
		t.Fatal(err)
	}
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM password_resets WHERE user_id=$1`, user.ID).Scan(&kept); err != nil || kept != 2 {
		t.Fatalf("after the cleanup %d links, %v", kept, err)
	}
	f.call("POST", "/v1/users/me/password", map[string]string{"current_password": testPassword, "new_password": chosenPassword}, session.AccessToken, 204)
	f.resetPassword(links[1], "yet another password", 410)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "ada", "password": chosenPassword}, "", 200)
}

// Without a mail server nothing is promised: capabilities say so, and asking is 503 disabled.
func TestForgottenPasswordWithoutMail(t *testing.T) {
	type capabilities struct {
		PasswordReset *bool `json:"password_reset"`
	}
	f := newFixture(t)
	if c := parse[capabilities](t, f.call("GET", "/v1/capabilities", nil, "", 200)); c.PasswordReset == nil || *c.PasswordReset {
		t.Fatal("a reset without mail")
	}
	f.denied("POST", "/v1/auth/password/forgot", map[string]string{"username": "ada"}, "", 503, "disabled", "")
	with, _ := recoveryFixture(t)
	if c := parse[capabilities](t, with.call("GET", "/v1/capabilities", nil, "", 200)); c.PasswordReset == nil || !*c.PasswordReset {
		t.Fatal("the reset is not announced")
	}
}
