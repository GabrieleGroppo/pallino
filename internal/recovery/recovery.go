// Package recovery sends the link that lets someone who forgot their password choose a new one.
package recovery

import (
	"context"
	"errors"
	"html"
	"log/slog"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/mail"
)

// Store is what the recovery asks of storage; *postgres.Store implements it.
type Store interface {
	// CreatePasswordReset keeps the digest of a new link's secret for the account with that email or username.
	// auth.ErrNotFound without such an account, auth.ErrTooManyResets when it has auth.ResetLinks links already.
	CreatePasswordReset(ctx context.Context, login string, digest []byte) (auth.User, error)
}

type Mailer interface {
	Send(context.Context, mail.Message) error
}

// Links takes the requests for a link and answers them on its own time. Whoever asks gets the same answer, just as
// fast, whether the account exists or not: only its inbox knows.
type Links struct {
	store     Store
	mailer    Mailer
	publicURL string
	logger    *slog.Logger
	asked     chan string
}

// waiting is how many requests wait at most for their message.
const waiting = 64

// publicURL is the origin links start with (PUBLIC_URL), without a trailing slash.
func New(store Store, mailer Mailer, publicURL string, logger *slog.Logger) *Links {
	return &Links{store: store, mailer: mailer, publicURL: publicURL, logger: logger, asked: make(chan string, waiting)}
}

// Ask queues a request for the account with that email or username, and says whether there was room for it.
func (l *Links) Ask(login string) bool {
	select {
	case l.asked <- login:
		return true
	default:
		return false
	}
}

// Run sends the messages, one at a time, until ctx ends. What is still waiting then is lost: the person asks again.
func (l *Links) Run(ctx context.Context) {
	for {
		select {
		case <-ctx.Done():
			return
		case login := <-l.asked:
			l.send(ctx, login)
		}
	}
}

// send never logs who asked, nor the link.
func (l *Links) send(ctx context.Context, login string) {
	secret, digest := auth.NewToken()
	create, cancel := context.WithTimeout(ctx, 10*time.Second)
	user, err := l.store.CreatePasswordReset(create, login, digest)
	cancel()
	if errors.Is(err, auth.ErrNotFound) || errors.Is(err, auth.ErrTooManyResets) {
		return
	}
	if err != nil {
		// Database error strings can contain user input; keep them out of logs.
		l.logger.Error("password reset not created")
		return
	}
	// The link's secret is in the fragment, as an invitation's: a browser never sends it to a server, its logs included.
	letter := message(user, l.publicURL+"/reset#"+secret)
	for wait := time.Second; ; wait *= 4 {
		if err = l.mailer.Send(ctx, letter); err == nil {
			return
		}
		if wait > 4*time.Second {
			break
		}
		select {
		case <-ctx.Done():
			return
		case <-time.After(wait):
		}
	}
	l.logger.Error("password reset not sent", "error", strings.ReplaceAll(err.Error(), user.Email, "…"))
}

// message says what the link is for. It names the account by its username, which can only hold a-z, 0-9 and _, and
// never by the person's name: anyone can register someone else's address, with a name that reads as an advert.
func message(user auth.User, link string) mail.Message {
	const life = "1 hour"
	text := "Someone asked to reset the password of the Pallino Cloud account @" + user.Username + ".\n\n" +
		"To choose a new password, open this link:\n\n" + link + "\n\n" +
		"It works once, and for " + life + ". Every device signs in again with the new password.\n\n" +
		"If it wasn't you, ignore this message: the password stays as it is.\n\n" +
		"This message was sent automatically: replies aren't read.\n"
	href := html.EscapeString(link)
	page := `<!doctype html><html lang="en"><body style="margin:0;padding:24px;background:#f6efe6;color:#2e2014;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:16px;line-height:1.5">` +
		`<div style="max-width:480px;margin:0 auto;padding:28px;background:#ffffff;border-radius:16px">` +
		`<h1 style="margin:0 0 16px;font-size:22px">Choose a new password</h1>` +
		`<p>Someone asked to reset the password of the Pallino Cloud account <strong>@` + html.EscapeString(user.Username) + `</strong>.</p>` +
		`<p style="margin:24px 0"><a href="` + href + `" style="display:inline-block;padding:12px 22px;background:#2e2014;color:#ffffff;border-radius:999px;text-decoration:none">Choose a new password</a></p>` +
		`<p>The link works once, and for ` + life + `. Every device signs in again with the new password.</p>` +
		`<p>If it wasn't you, ignore this message: the password stays as it is.</p>` +
		`<p style="margin:24px 0 0;color:#7a6a5a;font-size:13px">If the button doesn't open, copy this address into a browser:<br><a href="` + href + `" style="color:#7a6a5a;word-break:break-all">` + href + `</a></p>` +
		`<p style="margin:12px 0 0;color:#7a6a5a;font-size:13px">This message was sent automatically: replies aren't read.</p>` +
		`</div></body></html>`
	return mail.Message{To: user.Email, Subject: "Reset your Pallino password", Text: text, HTML: page}
}
