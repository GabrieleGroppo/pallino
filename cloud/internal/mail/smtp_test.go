package mail

import (
	"bufio"
	"context"
	"crypto/tls"
	"encoding/base64"
	"io"
	"mime"
	"mime/multipart"
	"mime/quotedprintable"
	"net"
	"net/http"
	"net/http/httptest"
	"net/mail"
	"strings"
	"testing"
	"time"
)

// smtpServer is an SMTP server for one connection: what it was told, and whether each line came over TLS.
type smtpServer struct {
	host, port string
	client     *tls.Config // trusts the server's certificate
	done       chan session
}

type session struct {
	auth, from, to, hello string
	secureAuth            bool
	data                  string
}

// listen starts the server. implicit: TLS from the first byte; offers: the extensions it announces in clear.
func listen(t *testing.T, implicit bool, offers ...string) *smtpServer {
	t.Helper()
	// A certificate for 127.0.0.1 and the authority that made it, as httptest has them.
	https := httptest.NewTLSServer(nil)
	defer https.Close()
	server := &tls.Config{Certificates: https.TLS.Certificates}
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { l.Close() })
	host, port, _ := net.SplitHostPort(l.Addr().String())
	s := &smtpServer{host: host, port: port, client: https.Client().Transport.(*http.Transport).TLSClientConfig, done: make(chan session, 1)}
	go func() {
		conn, err := l.Accept()
		if err != nil {
			return
		}
		defer conn.Close()
		if implicit {
			conn = tls.Server(conn, server)
		}
		s.done <- serve(conn, server, implicit, offers)
	}()
	return s
}

func serve(conn net.Conn, config *tls.Config, secure bool, offers []string) (got session) {
	r := bufio.NewReader(conn)
	say := func(line string) { _, _ = io.WriteString(conn, line+"\r\n") }
	say("220 test")
	for {
		line, err := r.ReadString('\n')
		if err != nil {
			return got
		}
		line = strings.TrimRight(line, "\r\n")
		verb, rest, _ := strings.Cut(line, " ")
		switch strings.ToUpper(verb) {
		case "EHLO":
			got.hello = rest
			say("250-test")
			for _, o := range offers {
				if o != "STARTTLS" || !secure {
					say("250-" + o)
				}
			}
			say("250 8BITMIME")
		case "STARTTLS":
			say("220 go")
			conn = tls.Server(conn, config)
			r, secure = bufio.NewReader(conn), true
		case "AUTH":
			secret, _ := base64.StdEncoding.DecodeString(strings.TrimPrefix(rest, "PLAIN "))
			got.auth, got.secureAuth = strings.ReplaceAll(string(secret), "\x00", "|"), secure
			say("235 ok")
		case "MAIL":
			got.from = rest
			say("250 ok")
		case "RCPT":
			got.to = rest
			say("250 ok")
		case "DATA":
			say("354 go")
			for {
				line, err := r.ReadString('\n')
				if err != nil {
					return got
				}
				if line == ".\r\n" {
					break
				}
				got.data += strings.TrimPrefix(line, ".")
			}
			say("250 ok")
		case "QUIT":
			say("221 bye")
			return got
		}
	}
}

func sender(t *testing.T, s *smtpServer, c Config) *SMTP {
	t.Helper()
	c.Host, c.Port = s.host, s.port
	c.From = "Pallino <no-reply@pallino.test>"
	m, err := NewSMTP(c)
	if err != nil {
		t.Fatal(err)
	}
	m.tls.RootCAs = s.client.RootCAs
	return m
}

var letter = Message{To: "ada@example.com", Subject: "Perché no?", Text: "Ciao, è un link:\nhttps://pallino.test/reset#" + strings.Repeat("a", 43) + "\n.\nfine\n", HTML: "<p>Ciao, è un link</p>"}

// With STARTTLS and with TLS from the first byte the message arrives whole, and the password only travels encrypted.
func TestSendOverTLS(t *testing.T) {
	for _, tc := range []struct {
		security Security
		implicit bool
	}{{StartTLS, false}, {TLS, true}} {
		s := listen(t, tc.implicit, "STARTTLS", "AUTH PLAIN")
		m := sender(t, s, Config{Security: tc.security, Username: "postmaster", Password: "secret"})
		if err := m.Send(context.Background(), letter); err != nil {
			t.Fatalf("%s: %v", tc.security, err)
		}
		got := <-s.done
		if got.auth != "|postmaster|secret" || !got.secureAuth {
			t.Errorf("%s: auth %q, over TLS %v", tc.security, got.auth, got.secureAuth)
		}
		if !strings.HasPrefix(got.from, "FROM:<no-reply@pallino.test>") || !strings.HasPrefix(got.to, "TO:<ada@example.com>") || got.hello != "pallino.test" {
			t.Errorf("%s: envelope %+v", tc.security, got)
		}
		read(t, got.data)
	}
}

// read is the message as a mail reader has it.
func read(t *testing.T, data string) {
	t.Helper()
	m, err := mail.ReadMessage(strings.NewReader(data))
	if err != nil {
		t.Fatal(err)
	}
	subject, err := new(mime.WordDecoder).DecodeHeader(m.Header.Get("Subject"))
	if err != nil || subject != letter.Subject {
		t.Errorf("subject %q %v", subject, err)
	}
	if date, err := m.Header.Date(); err != nil || time.Since(date) > time.Minute {
		t.Errorf("date %v %v", date, err)
	}
	if m.Header.Get("Auto-Submitted") != "auto-generated" || !strings.HasSuffix(m.Header.Get("Message-Id"), "@pallino.test>") ||
		m.Header.Get("From") != `"Pallino" <no-reply@pallino.test>` || m.Header.Get("To") != "<ada@example.com>" {
		t.Errorf("headers %v", m.Header)
	}
	kind, params, err := mime.ParseMediaType(m.Header.Get("Content-Type"))
	if err != nil || kind != "multipart/alternative" {
		t.Fatalf("content type %q %v", kind, err)
	}
	parts := multipart.NewReader(m.Body, params["boundary"])
	for _, want := range []struct{ kind, body string }{{"text/plain", letter.Text}, {"text/html", letter.HTML}} {
		p, err := parts.NextRawPart()
		if err != nil {
			t.Fatal(err)
		}
		body, err := io.ReadAll(quotedprintable.NewReader(p))
		if got := strings.ReplaceAll(string(body), "\r\n", "\n"); err != nil || got != want.body || !strings.HasPrefix(p.Header.Get("Content-Type"), want.kind) {
			t.Errorf("%s: %q %v", want.kind, got, err)
		}
	}
	if _, err = parts.NextRawPart(); err != io.EOF {
		t.Errorf("another part: %v", err)
	}
}

// A server that can't encrypt gets neither the password nor the message.
func TestSendRefusesClear(t *testing.T) {
	s := listen(t, false, "AUTH PLAIN")
	m := sender(t, s, Config{Security: StartTLS, Username: "postmaster", Password: "secret"})
	if err := m.Send(context.Background(), letter); err == nil || !strings.Contains(err.Error(), "STARTTLS") {
		t.Fatalf("sent in clear: %v", err)
	}
	if got := <-s.done; got.auth != "" || got.data != "" {
		t.Fatalf("something left in clear: %+v", got)
	}
}

// A certificate the system doesn't trust is refused before the password.
func TestSendChecksTheCertificate(t *testing.T) {
	s := listen(t, true, "AUTH PLAIN")
	m := sender(t, s, Config{Security: TLS, Username: "postmaster", Password: "secret"})
	m.tls.RootCAs = nil
	if err := m.Send(context.Background(), letter); err == nil {
		t.Fatal("trusted an unknown certificate")
	}
	if got := <-s.done; got.auth != "" {
		t.Fatalf("the password went to a stranger: %+v", got)
	}
}

// In clear only when asked, for a mail catcher, and never with a password.
func TestSendInClear(t *testing.T) {
	s := listen(t, false)
	if err := sender(t, s, Config{Security: Off}).Send(context.Background(), letter); err != nil {
		t.Fatal(err)
	}
	read(t, (<-s.done).data)
	if _, err := NewSMTP(Config{Host: "localhost", Port: "1025", Security: Off, Password: "secret", From: "no-reply@pallino.test"}); err == nil {
		t.Fatal("a password in clear")
	}
	if _, err := NewSMTP(Config{Host: "localhost", Port: "1025", Security: Off, From: "nobody"}); err == nil {
		t.Fatal("a sender without an address")
	}
}

// A server that accepts the connection and says nothing doesn't hold the sender past its context.
func TestSendGivesUp(t *testing.T) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer l.Close()
	host, port, _ := net.SplitHostPort(l.Addr().String())
	m, err := NewSMTP(Config{Host: host, Port: port, Security: StartTLS, From: "no-reply@pallino.test"})
	if err != nil {
		t.Fatal(err)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 50*time.Millisecond)
	defer cancel()
	start := time.Now()
	if err = m.Send(ctx, letter); err == nil || time.Since(start) > 5*time.Second {
		t.Fatalf("waited %v: %v", time.Since(start), err)
	}
}
