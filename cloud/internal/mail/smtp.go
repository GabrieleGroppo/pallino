// Package mail sends the server's own messages through an SMTP server: Mailgun, Resend, Brevo, or any other that
// speaks it. It is optional for self-hosted servers.
package mail

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/tls"
	"encoding/hex"
	"errors"
	"fmt"
	"mime"
	"mime/multipart"
	"mime/quotedprintable"
	"net"
	"net/mail"
	"net/smtp"
	"net/textproto"
	"strings"
	"time"
)

// Security is how the connection to the SMTP server is protected.
type Security string

const (
	// StartTLS begins in clear and moves to TLS before anything else is said; a server that can't is refused.
	StartTLS Security = "starttls"
	// TLS is encrypted from the first byte (ports 465 and 2465).
	TLS Security = "tls"
	// Off sends in clear: for a mail catcher on one's own computer, never with a password.
	Off Security = "off"
)

// Config is where and as whom the messages go out.
type Config struct {
	Host, Port         string
	Username, Password string
	Security           Security
	// From is the sender people see, "Pallino <no-reply@example.com>". Nobody reads what is sent back to it.
	From string
}

// Message is one message to one address, as plain text and as HTML.
type Message struct {
	To, Subject, Text, HTML string
}

// SMTP sends messages, each on a connection of its own: they are few and far between.
type SMTP struct {
	config Config
	from   *mail.Address
	// tls checks the server's certificate against its name; the tests add their own authority to it.
	tls *tls.Config
}

// sendTimeout is how long one message may take, from the connection to the server's answer.
const sendTimeout = 30 * time.Second

func NewSMTP(c Config) (*SMTP, error) {
	from, err := mail.ParseAddress(c.From)
	if err != nil {
		return nil, errors.New("invalid sender address")
	}
	if c.Security == Off && c.Password != "" {
		return nil, errors.New("an SMTP password needs TLS")
	}
	return &SMTP{config: c, from: from, tls: &tls.Config{ServerName: c.Host, MinVersion: tls.VersionTLS12}}, nil
}

// Send hands one message to the SMTP server. The error names the step and the server's reply, never the credentials.
func (s *SMTP) Send(ctx context.Context, m Message) error {
	to, err := mail.ParseAddress(m.To)
	if err != nil {
		return errors.New("invalid recipient address")
	}
	body, err := s.compose(to.Address, m, time.Now())
	if err != nil {
		return err
	}
	ctx, cancel := context.WithTimeout(ctx, sendTimeout)
	defer cancel()
	raw, err := (&net.Dialer{}).DialContext(ctx, "tcp", net.JoinHostPort(s.config.Host, s.config.Port))
	if err != nil {
		return fmt.Errorf("SMTP connection: %w", err)
	}
	// Closing the connection ends whatever step is waiting on it, at the deadline or when the server shuts down.
	stop := context.AfterFunc(ctx, func() { raw.Close() })
	defer stop()
	defer raw.Close()
	conn := raw
	if s.config.Security == TLS {
		conn = tls.Client(raw, s.tls)
	}
	client, err := smtp.NewClient(conn, s.config.Host)
	if err != nil {
		return fmt.Errorf("SMTP greeting: %w", err)
	}
	// The name after the sender's @: a container's own host name means nothing to the server.
	if err = client.Hello(domainOf(s.from.Address)); err != nil {
		return fmt.Errorf("SMTP greeting: %w", err)
	}
	if s.config.Security == StartTLS {
		if ok, _ := client.Extension("STARTTLS"); !ok {
			return errors.New("the SMTP server does not offer STARTTLS")
		}
		if err = client.StartTLS(s.tls); err != nil {
			return fmt.Errorf("SMTP STARTTLS: %w", err)
		}
	}
	if s.config.Username != "" {
		if err = client.Auth(smtp.PlainAuth("", s.config.Username, s.config.Password, s.config.Host)); err != nil {
			return fmt.Errorf("SMTP authentication: %w", err)
		}
	}
	if err = client.Mail(s.from.Address); err != nil {
		return fmt.Errorf("SMTP sender: %w", err)
	}
	if err = client.Rcpt(to.Address); err != nil {
		return fmt.Errorf("SMTP recipient: %w", err)
	}
	w, err := client.Data()
	if err != nil {
		return fmt.Errorf("SMTP message: %w", err)
	}
	if _, err = w.Write(body); err != nil {
		return fmt.Errorf("SMTP message: %w", err)
	}
	if err = w.Close(); err != nil {
		return fmt.Errorf("SMTP message: %w", err)
	}
	// The message is accepted: a failed goodbye does not take it back, and sending it again would double it.
	_ = client.Quit()
	return nil
}

func domainOf(address string) string { return address[strings.LastIndex(address, "@")+1:] }

// compose writes the message with its headers: text first and HTML after, the order in which a reader that shows
// both prefers the last.
func (s *SMTP) compose(to string, m Message, now time.Time) ([]byte, error) {
	if strings.ContainsAny(m.Subject, "\r\n") {
		return nil, errors.New("invalid subject")
	}
	var parts bytes.Buffer
	multi := multipart.NewWriter(&parts)
	for _, part := range []struct{ kind, body string }{{"text/plain", m.Text}, {"text/html", m.HTML}} {
		w, err := multi.CreatePart(textproto.MIMEHeader{"Content-Type": {part.kind + "; charset=utf-8"}, "Content-Transfer-Encoding": {"quoted-printable"}})
		if err != nil {
			return nil, err
		}
		q := quotedprintable.NewWriter(w)
		if _, err = q.Write([]byte(part.body)); err != nil {
			return nil, err
		}
		if err = q.Close(); err != nil {
			return nil, err
		}
	}
	if err := multi.Close(); err != nil {
		return nil, err
	}
	id := make([]byte, 16)
	_, _ = rand.Read(id)
	var out bytes.Buffer
	for _, h := range [][2]string{
		{"From", s.from.String()},
		{"To", (&mail.Address{Address: to}).String()},
		{"Subject", mime.QEncoding.Encode("utf-8", m.Subject)},
		{"Date", now.UTC().Format(time.RFC1123Z)},
		{"Message-ID", "<" + hex.EncodeToString(id) + "@" + domainOf(s.from.Address) + ">"},
		// Nobody wrote it by hand: out-of-office replies stay home (RFC 3834).
		{"Auto-Submitted", "auto-generated"},
		{"MIME-Version", "1.0"},
		{"Content-Type", `multipart/alternative; boundary="` + multi.Boundary() + `"`},
	} {
		out.WriteString(h[0] + ": " + h[1] + "\r\n")
	}
	out.WriteString("\r\n")
	out.Write(parts.Bytes())
	return out.Bytes(), nil
}
