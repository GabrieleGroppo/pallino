package recovery

import (
	"bytes"
	"context"
	"errors"
	"log/slog"
	"strings"
	"testing"
	"testing/synctest"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/mail"
)

type oneAccount struct{ user auth.User }

func (s oneAccount) CreatePasswordReset(_ context.Context, login string, _ []byte) (auth.User, error) {
	if login != s.user.Username {
		return auth.User{}, auth.ErrNotFound
	}
	return s.user, nil
}

// flaky refuses its first messages.
type flaky struct {
	refusals int
	tried    []time.Time
	sent     []mail.Message
}

func (f *flaky) Send(_ context.Context, m mail.Message) error {
	f.tried = append(f.tried, time.Now())
	if len(f.tried) <= f.refusals {
		return errors.New("550 no such user ada@example.com")
	}
	f.sent = append(f.sent, m)
	return nil
}

var ada = auth.User{Username: "ada", Email: "ada@example.com", FirstName: "WIN A PRIZE https://evil.example", LastName: "Lovelace"}

// run asks for each login and gives the worker all the time it wants.
func run(t *testing.T, mailer *flaky, logins ...string) (log string) {
	t.Helper()
	synctest.Test(t, func(t *testing.T) {
		var out bytes.Buffer
		links := New(oneAccount{ada}, mailer, "https://pallino.test", slog.New(slog.NewTextHandler(&out, nil)))
		ctx, cancel := context.WithCancel(t.Context())
		done := make(chan struct{})
		go func() { defer close(done); links.Run(ctx) }()
		for _, login := range logins {
			if !links.Ask(login) {
				t.Fatal("no room")
			}
		}
		time.Sleep(time.Minute)
		cancel()
		<-done
		log = out.String()
	})
	return log
}

// The message goes to the account's address with the link, and says nothing the account's owner didn't choose from
// a-z, 0-9 and _: whoever registers someone else's address can't write to them through it.
func TestMessage(t *testing.T) {
	mailer := &flaky{}
	if log := run(t, mailer, "nobody", "ada"); log != "" {
		t.Errorf("logged %s", log)
	}
	if len(mailer.sent) != 1 || mailer.sent[0].To != "ada@example.com" {
		t.Fatalf("sent %+v", mailer.sent)
	}
	for _, body := range []string{mailer.sent[0].Text, mailer.sent[0].HTML} {
		if !strings.Contains(body, "https://pallino.test/reset#") || !strings.Contains(body, "@ada") || strings.Contains(body, "PRIZE") {
			t.Errorf("body %s", body)
		}
	}
	// The template takes an address it doesn't trust out of the page, and would leave this in its place.
	html := mailer.sent[0].HTML
	if !strings.Contains(html, `src="https://pallino.test/icons/icon-192.png"`) || !strings.HasSuffix(html, "</html>\n") || strings.Contains(html, "ZgotmplZ") {
		t.Errorf("page %s", html)
	}
}

// A provider that stumbles is tried again; one that keeps refusing is given up on, and the log says why without the
// address.
func TestTriesAgain(t *testing.T) {
	mailer := &flaky{refusals: 2}
	if log := run(t, mailer, "ada"); log != "" || len(mailer.sent) != 1 {
		t.Errorf("sent %d, logged %s", len(mailer.sent), log)
	}
	mailer = &flaky{refusals: 100}
	log := run(t, mailer, "ada")
	if len(mailer.tried) != 3 || !strings.Contains(log, "550 no such user") || strings.Contains(log, "ada") {
		t.Errorf("tried %d times, logged %s", len(mailer.tried), log)
	}
}

// Requests wait in a queue with an end: past it the server says to come back later.
func TestQueueHasAnEnd(t *testing.T) {
	links := New(oneAccount{ada}, &flaky{}, "", slog.Default())
	for range waiting {
		if !links.Ask("ada") {
			t.Fatal("full too early")
		}
	}
	if links.Ask("ada") {
		t.Fatal("no end")
	}
}
