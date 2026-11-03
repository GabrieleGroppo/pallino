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
	server := httptest.NewServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{PublicURL: "https://spaces.example"}))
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
	if strings.HasPrefix(path, "/v1/pairings/") && (method == "GET" || strings.HasSuffix(path, "/claim")) {
		req.Header.Set("X-Pairing-Secret", token)
		req.Header.Del("Authorization")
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
func (f *fixture) account(username string) (auth.User, cloud.Tokens) {
	f.t.Helper()
	u := parse[auth.User](f.t, f.call("POST", "/v1/auth/register", map[string]any{"username": username, "email": username + "@example.com", "first_name": "First", "last_name": "Last", "password": "a long test passphrase"}, "", 201))
	tokens := parse[cloud.Tokens](f.t, f.call("POST", "/v1/auth/login", map[string]string{"username": strings.ToUpper(username), "password": "a long test passphrase"}, "", 200))
	return u, tokens
}
func (f *fixture) space(token, name string) cloud.Space {
	return parse[cloud.Space](f.t, f.call("POST", "/v1/spaces", map[string]any{"name": name, "palette": 1, "prompt": "test"}, token, 201))
}
func (f *fixture) invite(token string, space cloud.Space, recovery string) (cloud.Invitation, string) {
	f.t.Helper()
	path := "/v1/spaces/" + space.ID + "/invitations"
	if recovery != "" {
		path = "/v1/spaces/" + space.ID + "/members/" + recovery + "/recovery"
	}
	inv := parse[cloud.Invitation](f.t, f.call("POST", path, nil, token, 201))
	if time.Until(inv.ExpiresAt) > 7*24*time.Hour || time.Until(inv.ExpiresAt) < 7*24*time.Hour-time.Minute {
		f.t.Fatal("wrong invitation lifetime")
	}
	u, err := url.Parse(inv.Link)
	if err != nil || u.Host != "spaces.example" {
		f.t.Fatal("invalid public link")
	}
	return inv, u.Fragment
}
func (f *fixture) request(invite, accountToken string) (cloud.Pairing, string) {
	f.t.Helper()
	secret, _ := auth.NewToken()
	p := parse[cloud.Pairing](f.t, f.call("POST", "/v1/pairings", map[string]string{"invitation_token": invite, "request_secret": secret}, accountToken, 200))
	if len(p.Code) != 8 || p.Name == "" || time.Until(p.ExpiresAt) > 10*time.Minute || time.Until(p.ExpiresAt) < 9*time.Minute {
		f.t.Fatal("missing comparison information")
	}
	return p, secret
}
func (f *fixture) approve(owner string, space cloud.Space, p cloud.Pairing, name string) string {
	f.t.Helper()
	v := parse[map[string]string](f.t, f.call("POST", "/v1/spaces/"+space.ID+"/pairings/"+p.ID+"/approve", map[string]string{"name": name}, owner, 200))
	return v["membership_id"]
}
func (f *fixture) claim(p cloud.Pairing, secret string) cloud.Tokens {
	return parse[cloud.Tokens](f.t, f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 200))
}
func TestStandaloneMembershipLifecycle(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	other := f.space(owner.AccessToken, "Private")
	_, link := f.invite(owner.AccessToken, s, "")
	preview := f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": link}, "", 200)
	if !strings.Contains(string(preview), "owner") || !strings.Contains(string(preview), "Team") {
		t.Fatal("missing preview")
	}
	p, secret := f.request(link, "")
	loser, loserSecret := f.request(link, "")
	f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 409)
	f.call("GET", "/v1/spaces/"+s.ID, nil, secret, 401)
	pending := parse[[]cloud.Pairing](t, f.call("GET", "/v1/spaces/"+s.ID+"/pairings", nil, owner.AccessToken, 200))
	if len(pending) != 2 {
		t.Fatal("missing pending requests")
	}
	id := f.approve(owner.AccessToken, s, p, "Guest")
	result := parse[cloud.Pairing](t, f.call("GET", "/v1/pairings/"+loser.ID, nil, loserSecret, 200))
	if result.Status != "rejected" {
		t.Fatal("other request not invalidated")
	}
	f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": link}, "", 410)
	guest := f.claim(p, secret)
	f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 409)
	list := parse[[]cloud.Space](t, f.call("GET", "/v1/spaces", nil, guest.AccessToken, 200))
	if len(list) != 1 || list[0].ID != s.ID {
		t.Fatal("membership escaped space")
	}
	f.call("GET", "/v1/spaces/"+other.ID, nil, guest.AccessToken, 404)
	for _, path := range []string{"/v1/users/me", "/v1/spaces/" + s.ID + "/invitations", "/v1/spaces/" + s.ID + "/pairings"} {
		f.call("GET", path, nil, guest.AccessToken, 403)
	}
	f.call("POST", "/v1/users/me/password", map[string]string{"current_password": "anything", "new_password": "a long new password"}, guest.AccessToken, 403)
	f.call("POST", "/v1/spaces", map[string]any{"name": "escape"}, guest.AccessToken, 403)
	changed := parse[cloud.Space](t, f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Shared", "palette": 2, "version": list[0].Version}, guest.AccessToken, 200))
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Lost update", "palette": 2, "version": list[0].Version}, owner.AccessToken, 409)
	if changed.Version <= list[0].Version {
		t.Fatal("version did not advance")
	}
	_, recovery := f.invite(owner.AccessToken, s, id)
	rp, rs := f.request(recovery, "")
	f.call("GET", "/v1/spaces", nil, guest.AccessToken, 200)
	if f.approve(owner.AccessToken, s, rp, "Guest restored") != id {
		t.Fatal("recovery changed membership identity")
	}
	f.call("GET", "/v1/spaces", nil, guest.AccessToken, 401)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": guest.RefreshToken}, "", 401)
	restored := f.claim(rp, rs)
	f.call("DELETE", "/v1/spaces/"+s.ID+"/members/"+id, nil, restored.AccessToken, 204)
	f.call("GET", "/v1/spaces", nil, restored.AccessToken, 401)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": restored.RefreshToken}, "", 401)
	// Owner cannot leave; deleting a space cascades through invitations and pairings.
	f.call("DELETE", "/v1/spaces/"+s.ID+"/members/"+s.MembershipID, nil, owner.AccessToken, 404)
	f.call("DELETE", "/v1/spaces/"+s.ID, nil, owner.AccessToken, 204)
	f.call("GET", "/v1/spaces/"+other.ID, nil, owner.AccessToken, 200)
}
func TestAccountPairingAndUsername(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	user, member := f.account("member")
	s := f.space(owner.AccessToken, "Team")
	own := f.space(member.AccessToken, "Mine")
	_, link := f.invite(owner.AccessToken, s, "")
	f.call("POST", "/v1/pairings", map[string]string{"invitation_token": link, "request_secret": member.RefreshToken}, owner.AccessToken, 403)
	p, secret := f.request(link, member.AccessToken)
	rows := parse[[]cloud.Pairing](t, f.call("GET", "/v1/spaces/"+s.ID+"/pairings", nil, owner.AccessToken, 200))
	if rows[0].Username == nil || *rows[0].Username != "member" {
		t.Fatal("account not identified by username")
	}
	id := f.approve(owner.AccessToken, s, p, "Colleague")
	f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 409)
	var sessions int
	f.store.DB.QueryRow(`SELECT count(*) FROM auth_sessions WHERE user_id=$1`, user.ID).Scan(&sessions)
	if sessions != 1 {
		t.Fatal("owner issued an account credential")
	}
	spaces := parse[[]cloud.Space](t, f.call("GET", "/v1/spaces", nil, member.AccessToken, 200))
	if len(spaces) != 2 {
		t.Fatal("account membership missing")
	}
	inv, next := f.invite(owner.AccessToken, s, "")
	secret2, _ := auth.NewToken()
	already := parse[map[string]string](t, f.call("POST", "/v1/pairings", map[string]string{"invitation_token": next, "request_secret": secret2}, member.AccessToken, 200))
	if already["status"] != "already_member" {
		t.Fatal("not idempotent")
	}
	// Existing-member request didn't consume the invitation.
	f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": next}, "", 200)
	f.call("POST", "/v1/spaces/"+s.ID+"/members/"+id+"/recovery", nil, owner.AccessToken, 404)
	f.call("DELETE", "/v1/spaces/"+s.ID+"/members/"+id, nil, owner.AccessToken, 204)
	f.call("GET", "/v1/users/me", nil, member.AccessToken, 200)
	f.call("GET", "/v1/spaces/"+own.ID, nil, member.AccessToken, 200)
	f.call("GET", "/v1/spaces/"+s.ID, nil, member.AccessToken, 404)
	f.call("DELETE", "/v1/spaces/"+s.ID+"/invitations/"+inv.ID, nil, owner.AccessToken, 204)
	f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": next}, "", 410)
	f.call("PATCH", "/v1/users/me", map[string]string{"first_name": "First", "last_name": "Last", "username": "OWNER"}, member.AccessToken, 409)
	updated := parse[auth.User](t, f.call("PATCH", "/v1/users/me", map[string]string{"username": "New_name"}, member.AccessToken, 200))
	if updated.Username != "new_name" || updated.FirstName != "First" || updated.LastName != "Last" {
		t.Fatal("username not normalized")
	}
	f.call("POST", "/v1/auth/login", map[string]string{"username": "member", "password": "a long test passphrase"}, "", 401)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "NEW_NAME", "password": "a long test passphrase"}, "", 200)
	f.call("POST", "/v1/auth/login", map[string]string{"email": user.Email, "password": "a long test passphrase"}, "", 200)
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
	rotated := parse[cloud.Tokens](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": tokens.RefreshToken}, "", 200))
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
	fresh := parse[cloud.Tokens](t, f.call("POST", "/v1/auth/login", map[string]string{"username": "owner", "password": "a long test passphrase"}, "", 200))
	f.call("POST", "/v1/users/me/password", map[string]string{"current_password": "a long test passphrase", "new_password": "a different long passphrase"}, fresh.AccessToken, 204)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": fresh.RefreshToken}, "", 401)
	if _, err = f.store.IssueSession(ctx, user.ID, account.PasswordHash); err != auth.ErrInvalidCredentials {
		t.Fatalf("stale password issued session: %v", err)
	}
}
func TestPruneConsumedRefreshTokens(t *testing.T) {
	f := newFixture(t)
	_, first := f.account("owner")
	second := parse[cloud.Tokens](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": first.RefreshToken}, "", 200))
	current := parse[cloud.Tokens](t, f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": second.RefreshToken}, "", 200))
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
		f.call("GET", "/v1/spaces/"+s.ID+"/members", nil, owner.AccessToken, 200)
	}
	unknown, _ := auth.NewToken()
	for range 20 {
		f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": unknown}, "", 410)
	}
	f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": unknown}, "", 429)
	// The public budget is per route and does not consume the bearer budget.
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": owner.RefreshToken}, "", 200)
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
	for _, op := range []string{"spaces.list", "spaces.get", "members.list", "invitations.list", "pairings.list"} {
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
func TestConcurrentApprovalAndRefresh(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	_, link := f.invite(owner.AccessToken, s, "")
	first, fs := f.request(link, "")
	second, ss := f.request(link, "")
	ctx := context.Background()
	var wg sync.WaitGroup
	results := make(chan error, 2)
	for _, p := range []cloud.Pairing{first, second} {
		wg.Add(1)
		go func() {
			defer wg.Done()
			_, err := f.store.Execute(ctx, auth.TokenHash(owner.AccessToken), cloud.Command{Op: "pairings.approve", SpaceID: s.ID, ID: p.ID, Name: "Guest"})
			results <- err
		}()
	}
	wg.Wait()
	close(results)
	success, conflict := 0, 0
	for err := range results {
		if err == nil {
			success++
		} else if err == cloud.ErrConflict {
			conflict++
		} else {
			t.Fatal(err)
		}
	}
	if success != 1 || conflict != 1 {
		t.Fatal("invitation admitted multiple members")
	}
	var guest cloud.Tokens
	for _, entry := range []struct {
		p cloud.Pairing
		s string
	}{{first, fs}, {second, ss}} {
		v := parse[cloud.Pairing](t, f.call("GET", "/v1/pairings/"+entry.p.ID, nil, entry.s, 200))
		if v.Status == "approved" {
			guest = f.claim(entry.p, entry.s)
		}
	}
	results = make(chan error, 2)
	for range 2 {
		wg.Add(1)
		go func() {
			defer wg.Done()
			_, err := f.store.Refresh(ctx, auth.TokenHash(guest.RefreshToken))
			results <- err
		}()
	}
	wg.Wait()
	close(results)
	success, conflict = 0, 0
	for err := range results {
		if err == nil {
			success++
		} else if err == cloud.ErrUnauthorized {
			conflict++
		} else {
			t.Fatal(err)
		}
	}
	if success != 1 || conflict != 1 {
		t.Fatal("refresh replay was not detected")
	}
	var count int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM auth_sessions WHERE membership_id IS NOT NULL`).Scan(&count); err != nil || count != 0 {
		t.Fatal("replayed session was not revoked")
	}
}
func TestPairingExpiryAndRejection(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	inv, link := f.invite(owner.AccessToken, s, "")
	p, secret := f.request(link, "")
	f.call("GET", "/v1/pairings/"+p.ID, nil, owner.RefreshToken, 404)
	f.call("POST", "/v1/spaces/"+s.ID+"/pairings/"+p.ID+"/reject", nil, owner.AccessToken, 204)
	if v := parse[cloud.Pairing](t, f.call("GET", "/v1/pairings/"+p.ID, nil, secret, 200)); v.Status != "rejected" {
		t.Fatal("not rejected")
	}
	p, secret = f.request(link, "")
	if _, err := f.store.DB.Exec(`UPDATE pairings SET expires_at=now()-interval '1 second' WHERE id=$1`, p.ID); err != nil {
		t.Fatal(err)
	}
	f.call("POST", "/v1/spaces/"+s.ID+"/pairings/"+p.ID+"/approve", map[string]string{"name": "Expired"}, owner.AccessToken, 409)
	if v := parse[cloud.Pairing](t, f.call("GET", "/v1/pairings/"+p.ID, nil, secret, 200)); v.Status != "expired" {
		t.Fatal("expired request still pending")
	}
	if _, err := f.store.DB.Exec(`UPDATE space_invitations SET expires_at=now()-interval '1 second' WHERE id=$1`, inv.ID); err != nil {
		t.Fatal(err)
	}
	f.call("POST", "/v1/pairings/preview", map[string]string{"invitation_token": link}, "", 410)
}
func TestRegistrationDisabled(t *testing.T) {
	store := testStore(t)
	server := httptest.NewServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{RegistrationDisabled: true, PublicURL: "https://spaces.example"}))
	defer server.Close()
	f := &fixture{t, store, server}
	f.call("POST", "/v1/auth/register", map[string]string{}, "", 403)
	if _, err := store.CreateUserWithUsername(context.Background(), "admin@example.com", "A", "B", auth.HashPassword("a long test passphrase"), "admin"); err != nil {
		t.Fatal(err)
	}
	tokens := parse[cloud.Tokens](t, f.call("POST", "/v1/auth/login", map[string]string{"username": "admin", "password": "a long test passphrase"}, "", 200))
	s := f.space(tokens.AccessToken, "Closed server")
	_, link := f.invite(tokens.AccessToken, s, "")
	p, secret := f.request(link, "")
	f.approve(tokens.AccessToken, s, p, "Guest")
	f.claim(p, secret)
}

// Cross-process notifications, isolated snapshots and session closure use real
// streams rather than a recorder, exercising flushing and write deadlines.
func TestEventsAcrossInstances(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	_, link := f.invite(owner.AccessToken, s, "")
	p, secret := f.request(link, "")
	id := f.approve(owner.AccessToken, s, p, "Guest")
	guest := f.claim(p, secret)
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
	req.Header.Set("Authorization", "Bearer "+guest.AccessToken)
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
	f.call("PATCH", "/v1/spaces/"+s.ID, map[string]any{"name": "Updated", "version": 2, "palette": 1}, owner.AccessToken, 200)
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
	other := f.space(owner.AccessToken, "Unrelated")
	select {
	case line := <-lines:
		t.Fatalf("unrelated space leaked event: %s", line)
	case <-time.After(150 * time.Millisecond):
	}
	f.call("DELETE", "/v1/spaces/"+s.ID+"/members/"+id, nil, owner.AccessToken, 204)
	select {
	case _, ok := <-lines:
		if ok {
			t.Fatal("stream emitted after revocation")
		}
	case <-time.After(6 * time.Second):
		t.Fatal("revoked stream did not close")
	}
	f.call("GET", "/v1/spaces/"+other.ID, nil, owner.AccessToken, 200)
}

// cmd/api sets server read/write timeouts that httptest servers lack. Streams
// must outlive both: the handler extends the write deadline before each write.
func TestEventsSurviveServerTimeouts(t *testing.T) {
	store := testStore(t)
	server := httptest.NewUnstartedServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{PublicURL: "https://spaces.example"}))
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

func TestMigrationPreservesExistingAccount(t *testing.T) {
	s := unmigratedStore(t)
	ctx := context.Background()
	body, err := migrations.Files.ReadFile("001_auth.sql")
	if err != nil {
		t.Fatal(err)
	}
	if _, err = s.DB.Exec(string(body)); err != nil {
		t.Fatal(err)
	}
	if _, err = s.DB.Exec(`CREATE TABLE schema_migrations(name text PRIMARY KEY,checksum text NOT NULL,applied_at timestamptz NOT NULL DEFAULT now())`); err != nil {
		t.Fatal(err)
	}
	if _, err = s.DB.Exec(`INSERT INTO schema_migrations(name,checksum) VALUES('001_auth.sql',$1)`, fmt.Sprintf("%x", sha256.Sum256(body))); err != nil {
		t.Fatal(err)
	}
	var id string
	if err = s.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash) VALUES('old@example.com','Old','User',$1) RETURNING id::text`, auth.HashPassword("a long old passphrase")).Scan(&id); err != nil {
		t.Fatal(err)
	}
	token, digest := auth.NewToken()
	if _, err = s.DB.Exec(`INSERT INTO user_sessions(token_hash,user_id,expires_at) VALUES($1,$2,now()+interval '12 hours')`, digest, id); err != nil {
		t.Fatal(err)
	}
	for range 2 {
		if err = postgres.Migrate(ctx, s.DB); err != nil {
			t.Fatal(err)
		}
	}
	account, err := s.Authenticate(ctx, auth.TokenHash(token))
	if err != nil || account.ID != id || account.Username != "u_"+strings.ReplaceAll(id, "-", "") {
		t.Fatalf("legacy account lost: %+v %v", account, err)
	}
}
func TestRecoveryInvalidatesUnclaimedGrant(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	_, link := f.invite(owner.AccessToken, s, "")
	p, secret := f.request(link, "")
	id := f.approve(owner.AccessToken, s, p, "Guest")
	// Recover before the original device claims its approved credential.
	_, recovery := f.invite(owner.AccessToken, s, id)
	rp, rs := f.request(recovery, "")
	f.approve(owner.AccessToken, s, rp, "Recovered")
	f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 409)
	guest := f.claim(rp, rs)
	list := parse[[]cloud.Space](t, f.call("GET", "/v1/spaces", nil, guest.AccessToken, 200))
	if len(list) != 1 || list[0].MembershipID != id {
		t.Fatal("recovery did not preserve member")
	}
}
func TestPairingRequiresValidSuppliedSession(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	_, link := f.invite(owner.AccessToken, s, "")
	p, secret := f.request(link, "")
	f.approve(owner.AccessToken, s, p, "Guest")
	guest := f.claim(p, secret)
	_, next := f.invite(owner.AccessToken, s, "")
	requestSecret, _ := auth.NewToken()
	body := map[string]string{"invitation_token": next, "request_secret": requestSecret}
	f.call("POST", "/v1/pairings", body, owner.RefreshToken, 401)
	f.call("POST", "/v1/pairings", body, guest.AccessToken, 403)
	f.call("POST", "/v1/pairings", body, "malformed", 401)
	f.call("POST", "/v1/pairings", body, "", 200)
}
func TestExpiredRefreshAndClaim(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Team")
	_, link := f.invite(owner.AccessToken, s, "")
	p, secret := f.request(link, "")
	f.approve(owner.AccessToken, s, p, "Guest")
	if _, err := f.store.DB.Exec(`UPDATE pairings SET claim_until=now()-interval '1 second' WHERE id=$1`, p.ID); err != nil {
		t.Fatal(err)
	}
	f.call("POST", "/v1/pairings/"+p.ID+"/claim", nil, secret, 409)
	if _, err := f.store.DB.Exec(`UPDATE auth_sessions SET refresh_expires_at=now()-interval '1 second' WHERE access_hash=$1`, auth.TokenHash(owner.AccessToken)); err != nil {
		t.Fatal(err)
	}
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": owner.RefreshToken}, "", 401)
	f.call("GET", "/v1/users/me", nil, owner.AccessToken, 401)
}
