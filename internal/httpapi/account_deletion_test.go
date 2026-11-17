package httpapi_test

import (
	"bufio"
	"context"
	"net/http"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
)

const testPassword = "a long test passphrase"

// Deleting an account takes everything it keeps on the server, and nothing of
// other accounts; its email and username can be registered again.
func TestDeleteAccount(t *testing.T) {
	f := newFixture(t)
	owner, tokens := f.account("owner")
	_, other := f.account("other")
	work := f.space(tokens.AccessToken, "Work")
	gone := f.space(tokens.AccessToken, "Gone")
	f.call("DELETE", "/v1/spaces/"+gone.ID, nil, tokens.AccessToken, 204)
	theirs := f.space(other.AccessToken, "Theirs")
	// An invitation it made, and one it accepted.
	f.invite(tokens.AccessToken, work.ID)
	f.join(tokens.AccessToken, f.invite(other.AccessToken, theirs.ID), "")
	// A note it wrote in a space of another account, whose text another member then replaced: a version by it.
	note := aNote(theirs.ID, "Written by the owner", "body")
	written := f.round(tokens.AccessToken, roundWire{Notes: []noteWire{note}}).Outcomes[0].Note
	note.Base, note.Text.Base, note.Text.Body, note.Text.UpdatedAt = written.Revision, written.TextRevision, "replaced", past(time.Second)
	f.round(other.AccessToken, roundWire{Notes: []noteWire{note}})
	// A task it wrote there.
	f.round(tokens.AccessToken, roundWire{Tasks: []taskWire{aTask(theirs.ID, "Written by the owner")}})

	// The password is asked again; a wrong one changes nothing.
	refused := parse[map[string]map[string]string](t, f.call("POST", "/v1/users/me/delete", map[string]string{"password": "not the password at all"}, tokens.AccessToken, 401))
	if refused["error"]["code"] != "invalid_credentials" {
		t.Fatalf("wrong password not told apart from an ended session: %v", refused)
	}
	f.call("GET", "/v1/spaces/"+work.ID, nil, tokens.AccessToken, 200)
	f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword}, "", 401)
	f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword, "extra": "x"}, tokens.AccessToken, 400)

	f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword}, tokens.AccessToken, 204)
	f.call("GET", "/v1/users/me", nil, tokens.AccessToken, 401)
	f.call("GET", "/v1/spaces", nil, tokens.AccessToken, 401)
	f.call("POST", "/v1/auth/refresh", map[string]string{"refresh_token": tokens.RefreshToken}, "", 401)
	f.call("POST", "/v1/auth/login", map[string]string{"username": "owner", "password": testPassword}, "", 401)
	var users, spaces, memberships, tombstones, sessions, invitations, notes, tasks int
	if err := f.store.DB.QueryRow(`SELECT (SELECT count(*) FROM users WHERE id=$1),(SELECT count(*) FROM spaces WHERE owner_id=$1),
		(SELECT count(*) FROM space_memberships WHERE user_id=$1),(SELECT count(*) FROM space_tombstones WHERE user_id=$1),
		(SELECT count(*) FROM auth_sessions WHERE user_id=$1),(SELECT count(*) FROM space_invitations WHERE created_by=$1 OR accepted_by=$1),
		(SELECT count(*) FROM notes WHERE updated_by=$1 OR text_by=$1)+(SELECT count(*) FROM note_versions WHERE author_id=$1),
		(SELECT count(*) FROM tasks WHERE updated_by=$1)`, owner.ID).Scan(&users, &spaces, &memberships, &tombstones, &sessions, &invitations, &notes, &tasks); err != nil {
		t.Fatal(err)
	}
	if users+spaces+memberships+tombstones+sessions+invitations+notes+tasks != 0 {
		t.Fatalf("account data left: users=%d spaces=%d memberships=%d tombstones=%d sessions=%d invitations=%d notes=%d tasks=%d", users, spaces, memberships, tombstones, sessions, invitations, notes, tasks)
	}
	left := f.pull(other.AccessToken, 0)
	if len(left.Notes) != 1 || left.Notes[0].UpdatedBy != nil {
		t.Fatalf("the note it wrote in another's space did not stay, without its author: %+v", left.Notes)
	}
	if len(left.Tasks) != 1 || left.Tasks[0].UpdatedBy != nil {
		t.Fatalf("the task it wrote in another's space did not stay, without its author: %+v", left.Tasks)
	}
	if list := parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, other.AccessToken, 200)); len(list) != 1 || list[0].ID != theirs.ID || list[0].Version != theirs.Version || list[0].Name != theirs.Name {
		t.Fatalf("another account's spaces changed: %+v", list)
	}
	again, fresh := f.account("owner")
	if again.ID == owner.ID || fresh.AccessToken == "" {
		t.Fatalf("email and username not free again: %+v", again)
	}
	if list := parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, fresh.AccessToken, 200)); len(list) != 0 {
		t.Fatalf("a new account with the same email got old spaces: %+v", list)
	}
}

// An open event stream of a deleted account ends at its next check.
func TestDeletedAccountEventsEnd(t *testing.T) {
	f := newFixture(t)
	_, tokens := f.account("owner")
	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	req, _ := http.NewRequestWithContext(ctx, "GET", f.server.URL+"/v1/events", nil)
	req.Header.Set("Authorization", "Bearer "+tokens.AccessToken)
	res, err := f.server.Client().Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	lines := bufio.NewScanner(res.Body)
	if !lines.Scan() || lines.Text() != "event: changed" {
		t.Fatalf("no first event: %q", lines.Text())
	}
	f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword}, tokens.AccessToken, 204)
	for lines.Scan() {
	}
	if ctx.Err() != nil {
		t.Fatal("the stream of a deleted account stayed open")
	}
}

// Databases from before 006 delete accounts with their spaces too.
func TestMigrationLetsAccountsGo(t *testing.T) {
	s := unmigratedStore(t)
	ctx := context.Background()
	applyMigrations(t, s, "001_auth.sql", "002_collaboration.sql", "003_refresh_pruning.sql", "004_owner_only_spaces.sql", "005_space_sync.sql")
	var owner, space string
	if err := s.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username) VALUES('old@example.com','A','B','x','old') RETURNING id::text`).Scan(&owner); err != nil {
		t.Fatal(err)
	}
	if err := s.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Team',1) RETURNING id::text`, owner).Scan(&space); err != nil {
		t.Fatal(err)
	}
	if _, err := s.DB.Exec(`INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,'old','owner')`, space, owner); err != nil {
		t.Fatal(err)
	}
	if _, err := s.DB.Exec(`DELETE FROM users WHERE id=$1`, owner); err == nil {
		t.Fatal("005 already let accounts with spaces go")
	}
	for range 2 {
		if err := postgres.Migrate(ctx, s.DB); err != nil {
			t.Fatal(err)
		}
	}
	if err := s.DeleteUser(ctx, owner, "x"); err != nil {
		t.Fatal(err)
	}
	var left int
	if err := s.DB.QueryRow(`SELECT (SELECT count(*) FROM spaces)+(SELECT count(*) FROM space_memberships)`).Scan(&left); err != nil || left != 0 {
		t.Fatalf("spaces left after deleting their owner: %d %v", left, err)
	}
}
