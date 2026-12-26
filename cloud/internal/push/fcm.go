// Package push sends content-free change hints. It is optional for self-hosted servers.
package push

import (
	"bytes"
	"context"
	"crypto"
	"crypto/rand"
	"crypto/rsa"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"errors"
	"fmt"
	"github.com/GabrieleGroppo/pallino/cloud/internal/postgres"
	"io"
	"log/slog"
	"net/http"
	"net/url"
	"os"
	"strconv"
	"strings"
	"time"
)

type Sender struct {
	ProjectID string
	email     string
	key       *rsa.PrivateKey
	http      *http.Client
	token     string
	expires   time.Time
}

func New(path string) (*Sender, error) {
	b, err := os.ReadFile(path)
	if err != nil {
		return nil, errors.New("cannot read FCM credentials")
	}
	var c struct {
		Project string `json:"project_id"`
		Email   string `json:"client_email"`
		Key     string `json:"private_key"`
	}
	if json.Unmarshal(b, &c) != nil || c.Project == "" || c.Email == "" {
		return nil, errors.New("invalid FCM credentials")
	}
	block, _ := pem.Decode([]byte(c.Key))
	if block == nil {
		return nil, errors.New("invalid FCM private key")
	}
	parsed, err := x509.ParsePKCS8PrivateKey(block.Bytes)
	if err != nil {
		return nil, errors.New("invalid FCM private key")
	}
	key, ok := parsed.(*rsa.PrivateKey)
	if !ok {
		return nil, errors.New("FCM requires an RSA private key")
	}
	return &Sender{ProjectID: c.Project, email: c.Email, key: key, http: &http.Client{Timeout: 10 * time.Second}}, nil
}
func (s *Sender) authorize(ctx context.Context) error {
	if s.token != "" && time.Now().Add(time.Minute).Before(s.expires) {
		return nil
	}
	now := time.Now().Unix()
	claims, _ := json.Marshal(map[string]any{"iss": s.email, "scope": "https://www.googleapis.com/auth/firebase.messaging", "aud": "https://oauth2.googleapis.com/token", "iat": now, "exp": now + 3600})
	encode := base64.RawURLEncoding.EncodeToString
	unsigned := encode([]byte(`{"alg":"RS256","typ":"JWT"}`)) + "." + encode(claims)
	hash := sha256.Sum256([]byte(unsigned))
	sig, err := rsa.SignPKCS1v15(rand.Reader, s.key, crypto.SHA256, hash[:])
	if err != nil {
		return err
	}
	body := url.Values{"grant_type": {"urn:ietf:params:oauth:grant-type:jwt-bearer"}, "assertion": {unsigned + "." + encode(sig)}}
	req, err := http.NewRequestWithContext(ctx, "POST", "https://oauth2.googleapis.com/token", strings.NewReader(body.Encode()))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	response, err := s.http.Do(req)
	if err != nil {
		return err
	}
	defer response.Body.Close()
	if response.StatusCode != 200 {
		return fmt.Errorf("FCM authorization status %d", response.StatusCode)
	}
	var t struct {
		Access  string `json:"access_token"`
		Expires int64  `json:"expires_in"`
	}
	if err = json.NewDecoder(io.LimitReader(response.Body, 16384)).Decode(&t); err != nil {
		return err
	}
	if t.Access == "" || t.Expires <= 0 {
		return errors.New("invalid FCM authorization response")
	}
	s.token = t.Access
	s.expires = time.Now().Add(time.Duration(t.Expires) * time.Second)
	return nil
}

// Send returns gone only for an explicitly UNREGISTERED destination, never for a general 404.
func (s *Sender) Send(ctx context.Context, token string, revision int64) (gone bool, err error) {
	if err = s.authorize(ctx); err != nil {
		return false, err
	}
	b, _ := json.Marshal(map[string]any{"message": map[string]any{"token": token, "data": map[string]string{"changed": "true", "revision": strconv.FormatInt(revision, 10)}, "android": map[string]any{"priority": "normal", "collapse_key": "sync", "ttl": "86400s"}}})
	req, err := http.NewRequestWithContext(ctx, "POST", "https://fcm.googleapis.com/v1/projects/"+url.PathEscape(s.ProjectID)+"/messages:send", bytes.NewReader(b))
	if err != nil {
		return false, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+s.token)
	response, err := s.http.Do(req)
	if err != nil {
		return false, err
	}
	defer response.Body.Close()
	if response.StatusCode >= 200 && response.StatusCode < 300 {
		return false, nil
	}
	if response.StatusCode == 401 {
		s.token = ""
	}
	var v struct {
		Error struct {
			Details []struct {
				Code string `json:"errorCode"`
			} `json:"details"`
		} `json:"error"`
	}
	_ = json.NewDecoder(io.LimitReader(response.Body, 16384)).Decode(&v)
	for _, d := range v.Error.Details {
		if d.Code == "UNREGISTERED" {
			return true, nil
		}
	}
	return false, fmt.Errorf("FCM send status %d", response.StatusCode)
}

// Run coalesces database hints and retries failures on a bounded periodic wakeup.
// It never holds the transaction lock or an HTTP sync request open during network I/O.
func (s *Sender) Run(ctx context.Context, store *postgres.Store, logger *slog.Logger) {
	sent := map[string]int64{}
	ticker := time.NewTicker(30 * time.Second)
	defer ticker.Stop()
	changed := store.Changes()
	for ctx.Err() == nil {
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
		case <-changed:
			timer := time.NewTimer(2 * time.Second)
			select {
			case <-ctx.Done():
				timer.Stop()
				return
			case <-timer.C:
			}
		}
		// Taken before reading the devices: a change during this round's sends starts the next one, instead of
		// waiting for the tick.
		changed = store.Changes()
		devices, err := store.PushDevices(ctx)
		if err != nil {
			logger.Warn("push device lookup failed")
			continue
		}
		active := map[string]bool{}
		for _, d := range devices {
			active[d.Token] = true
			if old, ok := sent[d.Token]; ok && old >= d.Revision {
				continue
			}
			gone, err := s.Send(ctx, d.Token, d.Revision)
			if err != nil {
				logger.Warn("push delivery deferred")
				continue
			}
			if gone {
				_ = store.RemovePushDevice(ctx, d.Token)
			}
			sent[d.Token] = d.Revision
		}
		for token := range sent {
			if !active[token] {
				delete(sent, token)
			}
		}
	}
}
