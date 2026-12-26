package httpapi_test

import (
	"bufio"
	"context"
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
	"github.com/GabrieleGroppo/pallino-cloud/migrations"
)

type fixture struct {
	t      *testing.T
	store  *postgres.Store
	server *httptest.Server
}

func newFixture(t *testing.T) *fixture {
	t.Helper()
	store := testStore(t)
	server := documented(t, httptest.NewServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{PublicURL: publicURL})))
	t.Cleanup(server.Close)
	return &fixture{t, store, server}
}
func (f *fixture) call(method, path string, body any, token string, status int) []byte {
	f.t.Helper()
	data, _ := json.Marshal(body)
	req, err := http.NewRequest(method, f.server.URL+path, strings.NewReader(string(data)))
	if err != nil {
		f.t.Fatal(err)
	}
	req.Header.Set("Content-Type", "application/json")
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	res, err := f.server.Client().Do(req)
	if err != nil {
		f.t.Fatal(err)
	}
	defer res.Body.Close()
	out, err := io.ReadAll(res.Body)
	if err != nil {
		f.t.Fatal(err)
	}
	if res.StatusCode != status {
		f.t.Fatalf("%s %s: got %d want %d: %s", method, path, res.StatusCode, status, out)
	}
	return out
}
func parse[T any](t *testing.T, b []byte) T {
	t.Helper()
	var v T
	if err := json.Unmarshal(b, &v); err != nil {
		t.Fatal(err)
	}
	return v
}
func (f *fixture) account(username string) (userJSON, tokensJSON) {
	f.t.Helper()
	u := parse[userJSON](f.t, f.call("POST", "/v1/auth/register", map[string]any{"username": username, "email": username + "@example.com", "first_name": "First", "last_name": "Last", "password": "a long test passphrase"}, "", 201))
	tokens := parse[tokensJSON](f.t, f.call("POST", "/v1/auth/login", map[string]string{"username": strings.ToUpper(username), "password": "a long test passphrase"}, "", 200))
	return u, tokens
}
func (f *fixture) space(token, name string) spaceJSON {
	f.t.Helper()
	return parse[spaceJSON](f.t, f.call("POST", "/v1/spaces", map[string]any{"name": name, "palette": 1, "prompt": "test"}, token, 201))
}
func TestSpaceLifecycle(t *testing.T) {
	f := newFixture(t)
	owner, tokens := f.account("owner")
	s := f.space(tokens.AccessToken, "Team")
	other := f.space(tokens.AccessToken, "Private")
	if s.Role != "owner" || s.MembershipID == "" || s.Version != 1 || s.Name != "Team" || s.Palette != 1 || s.Prompt != "test" {
		t.Fatalf("unexpected space: %+v", s)
	}
	// Access goes through the creator's owner membership, ready for sharing.
	var memberships int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM space_memberships WHERE space_id=$1 AND user_id=$2 AND role='owner' AND id=$3`, s.ID, owner.ID, s.MembershipID).Scan(&memberships); err != nil || memberships != 1 {
		t.Fatalf("owner membership missing: %d %v", memberships, err)
	}
	if list := parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, tokens.AccessToken, 200)); len(list) != 2 {
		t.Fatalf("expected two spaces: %+v", list)
	}
	if got := parse[spaceJSON](t, f.call("GET", "/v1/spaces/"+s.ID, nil, tokens.AccessToken, 200)); got != s {
		t.Fatalf("space changed on read: %+v", got)
	}
	// PATCH replaces all metadata: an omitted prompt is cleared.
	changed := parse[spaceJSON](t, f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": " Racing ", "palette": 2, "version": s.Version}, tokens.AccessToken, 200))
	if changed.Name != "Racing" || changed.Palette != 2 || changed.Prompt != "" || changed.Version != s.Version+1 {
		t.Fatalf("update not applied: %+v", changed)
	}
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Lost update", "palette": 2, "version": s.Version}, tokens.AccessToken, 409)
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "No version", "palette": 2}, tokens.AccessToken, 400)
	for _, body := range []map[string]any{{"name": " ", "palette": 1}, {"name": "Team", "palette": 8}, {"name": strings.Repeat("a", 101), "palette": 1}, {"name": "Team", "prompt": strings.Repeat("a", 10001)}} {
		f.call("POST", "/v1/spaces", body, tokens.AccessToken, 400)
	}
	f.call("POST", "/v1/spaces", map[string]any{"name": "Team", "unexpected": true}, tokens.AccessToken, 400)
	f.call("GET", "/v1/spaces/not-a-uuid", nil, tokens.AccessToken, 400)
	f.call("GET", "/v1/spaces", nil, "", 401)
	f.call("POST", "/v1/spaces", map[string]any{"name": "Anonymous", "palette": 1}, "", 401)
	f.call("GET", "/v1/spaces", nil, "malformed", 401)
	// Spaces are private to their owner: other accounts cannot see or touch them.
	_, stranger := f.account("stranger")
	if list := parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, stranger.AccessToken, 200)); len(list) != 0 {
		t.Fatalf("foreign spaces listed: %+v", list)
	}
	f.call("GET", "/v1/spaces/"+s.ID, nil, stranger.AccessToken, 404)
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Taken", "palette": 1, "version": changed.Version}, stranger.AccessToken, 404)
	f.call("DELETE", "/v1/spaces/"+s.ID, nil, stranger.AccessToken, 404)
	mine := f.space(stranger.AccessToken, "Mine")
	if list := parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, stranger.AccessToken, 200)); len(list) != 1 || list[0].ID != mine.ID {
		t.Fatalf("wrong spaces for second account: %+v", list)
	}
	f.call("DELETE", "/v1/spaces/"+s.ID, nil, tokens.AccessToken, 204)
	f.call("GET", "/v1/spaces/"+s.ID, nil, tokens.AccessToken, 404)
	f.call("DELETE", "/v1/spaces/"+s.ID, nil, tokens.AccessToken, 404)
	f.call("GET", "/v1/spaces/"+other.ID, nil, tokens.AccessToken, 200)
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM space_memberships WHERE space_id=$1`, s.ID).Scan(&memberships); err != nil || memberships != 0 {
		t.Fatalf("memberships survived space deletion: %d %v", memberships, err)
	}
}
func TestUsername(t *testing.T) {
	f := newFixture(t)
	f.account("owner")
	user, member := f.account("member")
	f.call("PATCH", "/v1/users/me", map[string]string{"first_name": "First", "last_name": "Last", "username": "OWNER"}, member.AccessToken, 409)
	updated := parse[userJSON](t, f.call("PATCH", "/v1/users/me", map[string]string{"username": "New_name"}, member.AccessToken, 200))
	if updated.Username != "new_name" || updated.FirstName != "First" || updated.LastName != "Last" {
		t.Fatal("username not normalized")
	}
	f.call("POST", "/v1/auth/login", map[string]string{"username": "member", "password": "a long test passphrase"}, "", 401)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "NEW_NAME", "password": "a long test passphrase"}, "", 200)
	f.call("POST", "/v1/auth/login", map[string]string{"email": user.Email, "password": "a long test passphrase"}, "", 200)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "new_name", "email": user.Email, "password": "a long test passphrase"}, "", 400)
	f.call("POST", "/v1/auth/register", map[string]string{"username": "new_name", "email": "other@example.com", "first_name": "X", "last_name": "Y", "password": "a long test passphrase"}, "", 409)
}
func TestRefreshAndLegacySessions(t *testing.T) {
	f := newFixture(t)
	user, tokens := f.account("owner")
	ctx := context.Background()
	if _, err := f.store.DB.Exec(`UPDATE auth_sessions SET expires_at=now()-interval '1 second' WHERE access_hash=$1`, auth.TokenHash(tokens.AccessToken)); err != nil {
		t.Fatal(err)
	}
	f.call("GET", "/v1/users/me", nil, tokens.AccessToken, 401)
	rotated := parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": tokens.RefreshToken}, "", 200))
	if time.Until(rotated.ExpiresAt) < 14*time.Minute || time.Until(rotated.RefreshExpiresAt) < 89*24*time.Hour {
		t.Fatal("wrong renewal lifetime")
	}
	f.call("GET", "/v1/users/me", nil, rotated.AccessToken, 200)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": tokens.RefreshToken}, "", 401)
	f.call("GET", "/v1/users/me", nil, rotated.AccessToken, 401)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": rotated.RefreshToken}, "", 401)
	account, err := f.store.AccountByEmail(ctx, user.Email)
	if err != nil {
		t.Fatal(err)
	}
	legacy, ld := auth.NewToken()
	if err = f.store.CreateSession(ctx, user.ID, account.PasswordHash, ld, time.Now().Add(time.Hour)); err != nil {
		t.Fatal(err)
	}
	f.call("GET", "/v1/users/me", nil, legacy, 200)
	s := f.space(legacy, "Legacy session space")
	f.call("GET", "/v1/spaces/"+s.ID, nil, legacy, 200)
	f.call("POST", "/v1/auth/logout", nil, legacy, 204)
	f.call("GET", "/v1/users/me", nil, legacy, 401)
	fresh := parse[tokensJSON](t, f.call("POST", "/v1/auth/login", map[string]string{"username": "owner", "password": "a long test passphrase"}, "", 200))
	f.call("POST", "/v1/users/me/password", map[string]string{"current_password": "a long test passphrase", "new_password": "a different long passphrase"}, fresh.AccessToken, 204)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": fresh.RefreshToken}, "", 401)
	if _, err = f.store.IssueSession(ctx, user.ID, account.PasswordHash); err != auth.ErrInvalidCredentials {
		t.Fatalf("stale password issued session: %v", err)
	}
}

// A refresh whose answer never reaches the client (a timeout while the server wakes up, a cut connection, the app
// closed mid-request) is asked again with the same token. While nobody has used the pair it made, that is a retry:
// a new pair replaces the unused one, as many times as it takes. Once the new pair is used, through any route, the
// old token is a token used twice and ends the session, as does the withdrawn pair's refresh token.
func TestRefreshRetriedAfterLostAnswer(t *testing.T) {
	uses := map[string]func(f *fixture, space, token string){
		"profile": func(f *fixture, _, token string) { f.call("GET", "/v1/users/me", nil, token, 200) },
		"read":    func(f *fixture, space, token string) { f.call("GET", "/v1/spaces/"+space+"/members", nil, token, 200) },
		"write":   func(f *fixture, _, token string) { f.space(token, "Written") },
	}
	for name, use := range uses {
		t.Run(name, func(t *testing.T) {
			f := newFixture(t)
			_, login := f.account("owner")
			s := f.space(login.AccessToken, "Retries")
			refresh := func(token string, status int) tokensJSON {
				t.Helper()
				return parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": token}, "", status))
			}
			lost := refresh(login.RefreshToken, 200)
			lostAgain := refresh(login.RefreshToken, 200)
			got := refresh(login.RefreshToken, 200)
			for _, withdrawn := range []tokensJSON{lost, lostAgain} {
				f.call("GET", "/v1/users/me", nil, withdrawn.AccessToken, 401)
			}
			use(f, s.ID, got.AccessToken)
			refresh(login.RefreshToken, 401)
			f.call("GET", "/v1/users/me", nil, got.AccessToken, 401)
			refresh(got.RefreshToken, 401)
		})
	}
	t.Run("the next refresh goes on as usual", func(t *testing.T) {
		f := newFixture(t)
		_, login := f.account("owner")
		refresh := func(token string, status int) tokensJSON {
			t.Helper()
			return parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": token}, "", status))
		}
		refresh(login.RefreshToken, 200)
		got := refresh(login.RefreshToken, 200)
		next := refresh(got.RefreshToken, 200)
		f.call("GET", "/v1/users/me", nil, next.AccessToken, 200)
		after := refresh(next.RefreshToken, 200)
		f.call("GET", "/v1/users/me", nil, after.AccessToken, 200)
	})
	t.Run("a withdrawn pair's token ends the session", func(t *testing.T) {
		f := newFixture(t)
		_, login := f.account("owner")
		refresh := func(token string, status int) tokensJSON {
			t.Helper()
			return parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": token}, "", status))
		}
		lost := refresh(login.RefreshToken, 200)
		got := refresh(login.RefreshToken, 200)
		refresh(lost.RefreshToken, 401)
		f.call("GET", "/v1/users/me", nil, got.AccessToken, 401)
	})
	t.Run("a token two refreshes back ends the session", func(t *testing.T) {
		f := newFixture(t)
		_, login := f.account("owner")
		refresh := func(token string, status int) tokensJSON {
			t.Helper()
			return parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": token}, "", status))
		}
		first := refresh(login.RefreshToken, 200)
		second := refresh(first.RefreshToken, 200)
		refresh(login.RefreshToken, 401)
		f.call("GET", "/v1/users/me", nil, second.AccessToken, 401)
	})
}
func TestPruneConsumedRefreshTokens(t *testing.T) {
	f := newFixture(t)
	_, first := f.account("owner")
	second := parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": first.RefreshToken}, "", 200))
	current := parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": second.RefreshToken}, "", 200))
	if _, err := f.store.DB.Exec(`UPDATE refresh_tokens SET created_at=now()-interval '91 days' WHERE digest=$1`, auth.TokenHash(first.RefreshToken)); err != nil {
		t.Fatal(err)
	}
	if err := f.store.PruneSessions(context.Background()); err != nil {
		t.Fatal(err)
	}
	var consumed, active int
	if err := f.store.DB.QueryRow(`SELECT count(*) FILTER (WHERE consumed),count(*) FILTER (WHERE NOT consumed) FROM refresh_tokens`).Scan(&consumed, &active); err != nil {
		t.Fatal(err)
	}
	if consumed != 1 || active != 1 {
		t.Fatalf("pruned wrong refresh tokens: consumed=%d active=%d", consumed, active)
	}
	// A pruned token is unknown: rejected without revoking the live session.
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": first.RefreshToken}, "", 401)
	f.call("GET", "/v1/users/me", nil, current.AccessToken, 200)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": current.RefreshToken}, "", 200)
}
func TestRateLimitBudgets(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	// Bearer routes share a wider per-IP budget: snapshot reloads exceed 20/min.
	for range 30 {
		f.call("GET", "/v1/spaces", nil, owner.AccessToken, 200)
		f.call("GET", "/v1/spaces/"+s.ID, nil, owner.AccessToken, 200)
	}
	// Refresh keeps its own tight per-route budget.
	rotated := parse[tokensJSON](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": owner.RefreshToken}, "", 200))
	for range 19 {
		unknown, _ := auth.NewToken()
		f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": unknown}, "", 401)
	}
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": rotated.RefreshToken}, "", 429)
	// Exhausting it does not consume the bearer budget.
	f.call("GET", "/v1/spaces", nil, rotated.AccessToken, 200)
	f.call("GET", "/v1/spaces", nil, owner.AccessToken, 401)
}
func TestReadsDoNotWaitForWriteLock(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	ctx := context.Background()
	holder, err := f.store.DB.BeginTx(ctx, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer holder.Rollback()
	if _, err = holder.Exec(`SELECT pg_advisory_xact_lock(726155902)`); err != nil {
		t.Fatal(err)
	}
	digest := auth.TokenHash(owner.AccessToken)
	readCtx, stopRead := context.WithTimeout(ctx, 2*time.Second)
	defer stopRead()
	for _, op := range []string{"spaces.list", "spaces.get"} {
		if _, err = f.store.Execute(readCtx, digest, cloud.Command{Op: op, SpaceID: s.ID}); err != nil {
			t.Fatalf("%s waited for the write lock: %v", op, err)
		}
	}
	writeCtx, stopWrite := context.WithTimeout(ctx, 300*time.Millisecond)
	defer stopWrite()
	if _, err = f.store.Execute(writeCtx, digest, cloud.Command{Op: "spaces.update", SpaceID: s.ID, Name: "Racing", Palette: 1, Version: s.Version}); err == nil {
		t.Fatal("write did not wait for the shared lock")
	}
}

// Two refreshes of one token at once look like a client asking again for an answer that got lost, and the lock
// orders them: both answer, the second pair replaces the first, unused one, and the session stays. A token used
// twice after its pair was used still ends it (TestRefreshAndLegacySessions, TestRefreshRetriedAfterLostAnswer).
func TestConcurrentRefresh(t *testing.T) {
	f := newFixture(t)
	user, owner := f.account("owner")
	ctx := context.Background()
	var wg sync.WaitGroup
	results := make(chan cloud.Tokens, 2)
	for range 2 {
		wg.Add(1)
		go func() {
			defer wg.Done()
			tokens, err := f.store.Refresh(ctx, auth.TokenHash(owner.RefreshToken))
			if err != nil {
				t.Error(err)
			}
			results <- tokens
		}()
	}
	wg.Wait()
	close(results)
	live := 0
	var current cloud.Tokens
	for tokens := range results {
		if _, err := f.store.Principal(ctx, auth.TokenHash(tokens.AccessToken)); err == nil {
			live++
			current = tokens
		} else if err != cloud.ErrUnauthorized {
			t.Fatal(err)
		}
	}
	if live != 1 {
		t.Fatalf("%d pairs live after two refreshes of one token, want 1", live)
	}
	var count int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM auth_sessions WHERE user_id=$1`, user.ID).Scan(&count); err != nil || count != 1 {
		t.Fatal("the session did not survive a retried refresh")
	}
	if _, err := f.store.Refresh(ctx, auth.TokenHash(current.RefreshToken)); err != nil {
		t.Fatal(err)
	}
}
func TestRegistrationDisabled(t *testing.T) {
	store := testStore(t)
	server := httptest.NewServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{RegistrationDisabled: true}))
	defer server.Close()
	f := &fixture{t, store, server}
	f.call("POST", "/v1/auth/register", map[string]string{}, "", 403)
	if _, err := store.CreateUserWithUsername(context.Background(), "admin@example.com", "A", "B", auth.HashPassword("a long test passphrase"), "admin"); err != nil {
		t.Fatal(err)
	}
	tokens := parse[tokensJSON](t, f.call("POST", "/v1/auth/login", map[string]string{"username": "admin", "password": "a long test passphrase"}, "", 200))
	f.space(tokens.AccessToken, "Closed server")
}

// Cross-process notifications, isolated snapshots and session closure use real
// streams rather than a recorder, exercising flushing and write deadlines.
func TestEventsAcrossInstances(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, stranger := f.account("stranger")
	s := f.space(owner.AccessToken, "Team")
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	dsn := testDSN(t, f.store)
	listener, err := postgres.Open(ctx, dsn)
	if err != nil {
		t.Fatal(err)
	}
	defer listener.DB.Close()
	ready := listener.Changes()
	done := make(chan struct{})
	go func() { defer close(done); listener.Listen(ctx, dsn, slog.New(slog.NewTextHandler(io.Discard, nil))) }()
	defer func() { cancel(); <-done }()
	server := httptest.NewServer(httpapi.New(listener, slog.New(slog.NewTextHandler(io.Discard, nil))))
	defer server.Close()
	streamCtx, stop := context.WithTimeout(ctx, 12*time.Second)
	defer stop()
	req, _ := http.NewRequestWithContext(streamCtx, "GET", server.URL+"/v1/events", nil)
	req.Header.Set("Authorization", "Bearer "+owner.AccessToken)
	response, err := server.Client().Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer response.Body.Close()
	if response.StatusCode != 200 {
		t.Fatal(response.StatusCode)
	}
	lines := make(chan string, 32)
	go func() {
		defer close(lines)
		scanner := bufio.NewScanner(response.Body)
		for scanner.Scan() {
			if strings.HasPrefix(scanner.Text(), "event:") {
				lines <- scanner.Text()
			}
		}
	}()
	select {
	case <-lines:
	case <-streamCtx.Done():
		t.Fatal("no initial event")
	}
	// Wait for LISTEN registration, then assert its signal directly as well.
	select {
	case <-ready:
	case <-time.After(2 * time.Second):
		t.Fatal("listener did not connect")
	}
	signal := listener.Changes()
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Updated", "version": s.Version, "palette": 1}, owner.AccessToken, 200)
	select {
	case <-signal:
	case <-time.After(2 * time.Second):
		t.Fatal("cross-instance NOTIFY not received")
	}
	select {
	case <-lines:
	case <-time.After(2 * time.Second):
		t.Fatal("no cross-instance SSE update")
	}
	f.space(stranger.AccessToken, "Unrelated")
	select {
	case line := <-lines:
		t.Fatalf("another account's space leaked an event: %s", line)
	case <-time.After(150 * time.Millisecond):
	}
	// Revoking the session closes the stream at the next periodic check.
	f.call("POST", "/v1/auth/logout", nil, owner.AccessToken, 204)
	select {
	case _, ok := <-lines:
		if ok {
			t.Fatal("stream emitted after revocation")
		}
	case <-time.After(6 * time.Second):
		t.Fatal("revoked stream did not close")
	}
}

// cmd/api sets server read/write timeouts that httptest servers lack. Streams
// must outlive both: the handler extends the write deadline before each write.
func TestEventsSurviveServerTimeouts(t *testing.T) {
	store := testStore(t)
	server := httptest.NewUnstartedServer(httpapi.New(store, slog.New(slog.NewTextHandler(io.Discard, nil))))
	server.Config.ReadTimeout = time.Second
	server.Config.WriteTimeout = time.Second
	server.Start()
	t.Cleanup(server.Close)
	f := &fixture{t, store, server}
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
	defer cancel()
	req, _ := http.NewRequestWithContext(ctx, "GET", server.URL+"/v1/events", nil)
	req.Header.Set("Authorization", "Bearer "+owner.AccessToken)
	response, err := server.Client().Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer response.Body.Close()
	lines := make(chan string, 32)
	go func() {
		defer close(lines)
		scanner := bufio.NewScanner(response.Body)
		for scanner.Scan() {
			if strings.HasPrefix(scanner.Text(), "event:") {
				lines <- scanner.Text()
			}
		}
	}()
	if _, ok := <-lines; !ok {
		t.Fatal("no initial event")
	}
	time.Sleep(1500 * time.Millisecond)
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Updated", "palette": 1, "version": s.Version}, owner.AccessToken, 200)
	// Without a listener the periodic check (every 5 seconds) reports the change.
	select {
	case _, ok := <-lines:
		if !ok {
			t.Fatal("stream closed by a server timeout")
		}
	case <-time.After(7 * time.Second):
		t.Fatal("no update after the server timeouts")
	}
}

func testDSN(t *testing.T, s *postgres.Store) string {
	t.Helper()
	var schema string
	if err := s.DB.QueryRow(`SELECT current_schema()`).Scan(&schema); err != nil {
		t.Fatal(err)
	}
	u, err := url.Parse(os.Getenv("TEST_DATABASE_URL"))
	if err != nil {
		t.Fatal(err)
	}
	q := u.Query()
	q.Set("search_path", schema)
	u.RawQuery = q.Encode()
	return u.String()
}

// applyMigrations reproduces a database last migrated by an older release.
func applyMigrations(t *testing.T, s *postgres.Store, names ...string) {
	t.Helper()
	if _, err := s.DB.Exec(`CREATE TABLE schema_migrations(name text PRIMARY KEY,checksum text NOT NULL,applied_at timestamptz NOT NULL DEFAULT now())`); err != nil {
		t.Fatal(err)
	}
	for _, name := range names {
		body, err := migrations.Files.ReadFile(name)
		if err != nil {
			t.Fatal(err)
		}
		if _, err = s.DB.Exec(string(body)); err != nil {
			t.Fatalf("%s: %v", name, err)
		}
		if _, err = s.DB.Exec(`INSERT INTO schema_migrations(name,checksum) VALUES($1,$2)`, name, fmt.Sprintf("%x", sha256.Sum256(body))); err != nil {
			t.Fatal(err)
		}
	}
}
func TestMigrationPreservesExistingAccount(t *testing.T) {
	s := unmigratedStore(t)
	ctx := context.Background()
	applyMigrations(t, s, "001_auth.sql")
	var id string
	if err := s.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash) VALUES('old@example.com','Old','User',$1) RETURNING id::text`, auth.HashPassword("a long old passphrase")).Scan(&id); err != nil {
		t.Fatal(err)
	}
	token, digest := auth.NewToken()
	if _, err := s.DB.Exec(`INSERT INTO user_sessions(token_hash,user_id,expires_at) VALUES($1,$2,now()+interval '12 hours')`, digest, id); err != nil {
		t.Fatal(err)
	}
	for range 2 {
		if err := postgres.Migrate(ctx, s.DB); err != nil {
			t.Fatal(err)
		}
	}
	account, err := s.Authenticate(ctx, auth.TokenHash(token))
	if err != nil || account.ID != id || account.Username != "u_"+strings.ReplaceAll(id, "-", "") {
		t.Fatalf("legacy account lost: %+v %v", account, err)
	}
}

// Databases that ran the shared-space schema keep owners, their spaces and
// account sessions; guests, invitations and pairings are removed.
func TestMigrationRemovesSharing(t *testing.T) {
	s := unmigratedStore(t)
	ctx := context.Background()
	applyMigrations(t, s, "001_auth.sql", "002_collaboration.sql", "003_refresh_pruning.sql")
	var owner, member, space, ownerMembership, guest, guestSession, invitation string
	for username, dst := range map[string]*string{"owner": &owner, "member": &member} {
		if err := s.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username) VALUES($1||'@example.com','A','B','x',$1) RETURNING id::text`, username).Scan(dst); err != nil {
			t.Fatal(err)
		}
	}
	if err := s.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Team',1) RETURNING id::text`, owner).Scan(&space); err != nil {
		t.Fatal(err)
	}
	if err := s.DB.QueryRow(`INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,'owner','owner') RETURNING id::text`, space, owner).Scan(&ownerMembership); err != nil {
		t.Fatal(err)
	}
	if _, err := s.DB.Exec(`INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,'Colleague','member')`, space, member); err != nil {
		t.Fatal(err)
	}
	if err := s.DB.QueryRow(`INSERT INTO space_memberships(space_id,name,role) VALUES($1,'Guest','member') RETURNING id::text`, space).Scan(&guest); err != nil {
		t.Fatal(err)
	}
	ownerToken, ownerDigest := auth.NewToken()
	if _, err := s.DB.Exec(`INSERT INTO auth_sessions(user_id,access_hash,expires_at,refresh_expires_at) VALUES($1,$2,now()+interval '15 minutes',now()+interval '90 days')`, owner, ownerDigest); err != nil {
		t.Fatal(err)
	}
	_, guestDigest := auth.NewToken()
	if err := s.DB.QueryRow(`INSERT INTO auth_sessions(membership_id,access_hash,expires_at,refresh_expires_at) VALUES($1,$2,now()+interval '15 minutes',now()+interval '90 days') RETURNING id::text`, guest, guestDigest).Scan(&guestSession); err != nil {
		t.Fatal(err)
	}
	_, refreshDigest := auth.NewToken()
	if _, err := s.DB.Exec(`INSERT INTO refresh_tokens(digest,session_id) VALUES($1,$2)`, refreshDigest, guestSession); err != nil {
		t.Fatal(err)
	}
	_, inviteDigest := auth.NewToken()
	if err := s.DB.QueryRow(`INSERT INTO space_invitations(space_id,digest) VALUES($1,$2) RETURNING id::text`, space, inviteDigest).Scan(&invitation); err != nil {
		t.Fatal(err)
	}
	_, pairingDigest := auth.NewToken()
	if _, err := s.DB.Exec(`INSERT INTO pairings(invitation_id,digest,code,name,status,expires_at,membership_id) VALUES($1,$2,'12345678','Guest','approved',now()+interval '10 minutes',$3)`, invitation, pairingDigest, guest); err != nil {
		t.Fatal(err)
	}
	for range 2 {
		if err := postgres.Migrate(ctx, s.DB); err != nil {
			t.Fatal(err)
		}
	}
	// 010 brings invitations back as single-use links: a new table, with none of the old rows.
	var dropped, invitations, sessions, refresh int
	if err := s.DB.QueryRow(`SELECT (SELECT count(*) FROM pg_tables WHERE schemaname=current_schema() AND tablename='pairings'),(SELECT count(*) FROM space_invitations)`).Scan(&dropped, &invitations); err != nil || dropped != 0 || invitations != 0 {
		t.Fatalf("sharing of before survived: pairings=%d invitations=%d %v", dropped, invitations, err)
	}
	if err := s.DB.QueryRow(`SELECT (SELECT count(*) FROM auth_sessions),(SELECT count(*) FROM refresh_tokens)`).Scan(&sessions, &refresh); err != nil || sessions != 1 || refresh != 0 {
		t.Fatalf("guest credentials survived: sessions=%d refresh=%d %v", sessions, refresh, err)
	}
	var memberships []string
	rows, err := s.DB.Query(`SELECT id::text FROM space_memberships`)
	if err != nil {
		t.Fatal(err)
	}
	defer rows.Close()
	for rows.Next() {
		var id string
		if err = rows.Scan(&id); err != nil {
			t.Fatal(err)
		}
		memberships = append(memberships, id)
	}
	if err = rows.Err(); err != nil || len(memberships) != 1 || memberships[0] != ownerMembership {
		t.Fatalf("only the owner membership should remain: %v %v", memberships, err)
	}
	result, err := s.Execute(ctx, auth.TokenHash(ownerToken), cloud.Command{Op: "spaces.list"})
	if err != nil {
		t.Fatal(err)
	}
	if list := result.([]cloud.Space); len(list) != 1 || list[0].ID != space || list[0].Role != "owner" || list[0].MembershipID != ownerMembership {
		t.Fatalf("owner lost the space: %+v", list)
	}
	// Every session now needs an account, and so does every membership.
	_, orphan := auth.NewToken()
	if _, err = s.DB.Exec(`INSERT INTO auth_sessions(access_hash,expires_at,refresh_expires_at) VALUES($1,now(),now())`, orphan); err == nil {
		t.Fatal("session without account accepted")
	}
	if _, err = s.DB.Exec(`INSERT INTO space_memberships(space_id,name,role) VALUES($1,'Guest','member')`, space); err == nil {
		t.Fatal("membership without account accepted")
	}
}
