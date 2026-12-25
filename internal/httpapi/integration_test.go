package httpapi_test

import (
	"context"
	"crypto/rand"
	"database/sql"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
)

func testStore(t *testing.T) *postgres.Store {
	t.Helper()
	store := unmigratedStore(t)
	for range 2 {
		if err := postgres.Migrate(context.Background(), store.DB); err != nil {
			t.Fatal(err)
		}
	}
	return store
}
func unmigratedStore(t *testing.T) *postgres.Store {
	t.Helper()
	dsn := os.Getenv("TEST_DATABASE_URL")
	if dsn == "" {
		t.Skip("set TEST_DATABASE_URL to run PostgreSQL integration tests")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	admin, err := sql.Open("pgx", dsn)
	if err != nil {
		t.Fatal(err)
	}
	suffix := make([]byte, 12)
	_, _ = rand.Read(suffix)
	schema := "test_" + hex.EncodeToString(suffix)
	if _, err := admin.ExecContext(ctx, `CREATE SCHEMA `+schema); err != nil {
		admin.Close()
		t.Fatal(err)
	}
	t.Cleanup(func() {
		_, err := admin.Exec(`DROP SCHEMA ` + schema + ` CASCADE`)
		if err != nil {
			t.Error(err)
		}
		admin.Close()
	})
	u, err := url.Parse(dsn)
	if err != nil {
		t.Fatal(err)
	}
	query := u.Query()
	query.Set("search_path", schema)
	u.RawQuery = query.Encode()
	store, err := postgres.Open(ctx, u.String())
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { store.DB.Close() })
	return store
}

func TestAccountLifecycle(t *testing.T) {
	store := testStore(t)
	server := httptest.NewServer(httpapi.New(store, slog.New(slog.NewTextHandler(io.Discard, nil))))
	defer server.Close()
	call := func(method, path, body, token string, status int) string {
		t.Helper()
		req, err := http.NewRequest(method, server.URL+path, strings.NewReader(body))
		if err != nil {
			t.Fatal(err)
		}
		req.Header.Set("Content-Type", "application/json")
		if token != "" {
			req.Header.Set("Authorization", "Bearer "+token)
		}
		response, err := server.Client().Do(req)
		if err != nil {
			t.Fatal(err)
		}
		defer response.Body.Close()
		b, err := io.ReadAll(response.Body)
		if err != nil {
			t.Fatal(err)
		}
		if response.StatusCode != status {
			t.Fatalf("%s %s: status=%d want=%d", method, path, response.StatusCode, status)
		}
		if strings.Contains(string(b), "argon2id") || strings.Contains(string(b), "password_hash") {
			t.Fatal("response contains hash")
		}
		return string(b)
	}
	password := "a long test passphrase"
	newPassword := "a new longer test passphrase"
	registration := `{"email":" Ada@Example.COM ","first_name":"Ada","last_name":"Lovelace","password":"` + password + `"}`
	call("GET", "/health/ready", "", "", 200)
	body := call("POST", "/v1/auth/register", registration, "", 201)
	var user userJSON
	if err := json.Unmarshal([]byte(body), &user); err != nil {
		t.Fatal(err)
	}
	if len(user.ID) != 36 || user.Email != "ada@example.com" {
		t.Fatal("unexpected user")
	}
	call("POST", "/v1/auth/register", registration, "", 409)
	account, err := store.AccountByEmail(context.Background(), user.Email)
	if err != nil || !auth.VerifyPassword(account.PasswordHash, password) {
		t.Fatal("password was not hashed correctly")
	}
	if _, err := store.DB.Exec(`INSERT INTO users(email,first_name,last_name,password_hash,username) VALUES ('ADA@example.com','A','B','invalid','invalid_email')`); err == nil {
		t.Fatal("database accepted noncanonical email")
	}
	unknown := call("POST", "/v1/auth/login", `{"email":"unknown@example.com","password":"wrong"}`, "", 401)
	wrong := call("POST", "/v1/auth/login", `{"email":"ada@example.com","password":"wrong"}`, "", 401)
	if unknown != wrong {
		t.Fatal("login reveals unknown accounts")
	}
	login := func(password string) string {
		t.Helper()
		body := call("POST", "/v1/auth/login", `{"email":"ADA@example.com","password":"`+password+`"}`, "", 200)
		var session struct {
			Token string `json:"access_token"`
		}
		if err := json.Unmarshal([]byte(body), &session); err != nil || len(session.Token) != 43 {
			t.Fatal("invalid session response")
		}
		return session.Token
	}
	first, second := login(password), login(password)
	var count int
	if err := store.DB.QueryRow(`SELECT count(*) FROM auth_sessions WHERE access_hash=$1`, auth.TokenHash(first)).Scan(&count); err != nil || count != 1 {
		t.Fatal("missing session digest")
	}
	call("GET", "/v1/users/me", "", first, 200)
	body = call("PATCH", "/v1/users/me", `{"first_name":"Augusta Ada","last_name":"Lovelace"}`, first, 200)
	if !strings.Contains(body, "Augusta Ada") {
		t.Fatal("profile not updated")
	}
	call("PATCH", "/v1/users/me", `{"first_name":" ","last_name":"Lovelace"}`, first, 400)
	call("POST", "/v1/users/me/password", `{"current_password":"wrong","new_password":"`+newPassword+`"}`, first, 401)
	call("GET", "/v1/users/me", "", first, 200)
	call("POST", "/v1/users/me/password", `{"current_password":"`+password+`","new_password":"`+newPassword+`"}`, first, 204)
	call("GET", "/v1/users/me", "", first, 401)
	call("GET", "/v1/users/me", "", second, 401)
	// An in-flight login holding the old hash must not bypass revocation.
	_, digest := auth.NewToken()
	if err := store.CreateSession(context.Background(), user.ID, account.PasswordHash, digest, time.Now().Add(time.Hour)); !errors.Is(err, auth.ErrInvalidCredentials) {
		t.Fatal("old password issued a new session")
	}
	call("POST", "/v1/auth/login", `{"email":"ada@example.com","password":"`+password+`"}`, "", 401)
	third := login(newPassword)
	call("POST", "/v1/auth/logout", "", third, 204)
	call("GET", "/v1/users/me", "", third, 401)
	fourth := login(newPassword)
	if _, err := store.DB.Exec(`UPDATE auth_sessions SET expires_at=now()-interval '1 second',refresh_expires_at=now()-interval '1 second' WHERE access_hash=$1`, auth.TokenHash(fourth)); err != nil {
		t.Fatal(err)
	}
	call("GET", "/v1/users/me", "", fourth, 401)
	if err := store.PruneSessions(context.Background()); err != nil {
		t.Fatal(err)
	}
	if err := store.DB.QueryRow(`SELECT count(*) FROM auth_sessions`).Scan(&count); err != nil || count != 0 {
		t.Fatal("session cleanup failed")
	}
	rows, err := store.DB.Query(`SELECT tablename FROM pg_tables WHERE schemaname=current_schema() ORDER BY tablename`)
	if err != nil {
		t.Fatal(err)
	}
	defer rows.Close()
	var tables []string
	for rows.Next() {
		var table string
		if err := rows.Scan(&table); err != nil {
			t.Fatal(err)
		}
		tables = append(tables, table)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	if strings.Join(tables, ",") != "api_key_grants,api_keys,auth_sessions,blobs,content_tombstones,note_versions,notes,password_resets,project_aliases,projects,push_devices,refresh_tokens,released_blobs,schema_migrations,space_invitations,space_memberships,space_tombstones,spaces,sync_counter,tasks,user_sessions,users" {
		t.Fatalf("unexpected tables: %v", tables)
	}
	if _, err := store.DB.Exec(`UPDATE schema_migrations SET checksum='changed'`); err != nil {
		t.Fatal(err)
	}
	if err := postgres.Migrate(context.Background(), store.DB); err == nil {
		t.Fatal("modified migration was accepted")
	}
}
