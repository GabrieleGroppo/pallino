package httpapi_test

import (
	"context"
	"crypto/rand"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
)

// The contract as a client reads it: tests decode responses into their own
// types, not into the server's DTOs or domain types.
type spaceJSON struct {
	ID           string    `json:"id"`
	Name         string    `json:"name"`
	Palette      int       `json:"palette"`
	Prompt       string    `json:"prompt"`
	Version      int64     `json:"version"`
	Role         string    `json:"role"`
	MembershipID string    `json:"membership_id"`
	UpdatedAt    time.Time `json:"updated_at"`
}
type syncSpaceJSON struct {
	ID        string    `json:"id"`
	Name      string    `json:"name"`
	Palette   int       `json:"palette"`
	Prompt    string    `json:"prompt"`
	UpdatedAt time.Time `json:"updated_at"`
}
type tombstoneJSON struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
}
type syncJSON struct {
	Spaces   []spaceJSON     `json:"spaces"`
	Deleted  []tombstoneJSON `json:"deleted"`
	Rejected []string        `json:"rejected"`
}

func newUUID() string {
	b := make([]byte, 16)
	_, _ = rand.Read(b)
	b[6] = b[6]&0x0f | 0x40
	b[8] = b[8]&0x3f | 0x80
	return fmt.Sprintf("%x-%x-%x-%x-%x", b[0:4], b[4:6], b[6:8], b[8:10], b[10:])
}

type syncBody struct {
	Spaces  []syncSpaceJSON `json:"spaces"`
	Deleted []tombstoneJSON `json:"deleted"`
}

func (f *fixture) sync(token string, body syncBody) syncJSON {
	f.t.Helper()
	if body.Spaces == nil {
		body.Spaces = []syncSpaceJSON{}
	}
	if body.Deleted == nil {
		body.Deleted = []tombstoneJSON{}
	}
	return parse[syncJSON](f.t, f.call("POST", "/v1/spaces/sync", body, token, 200))
}

func find(r syncJSON, id string) (spaceJSON, bool) {
	for _, s := range r.Spaces {
		if s.ID == id {
			return s, true
		}
	}
	return spaceJSON{}, false
}

func tombstoned(r syncJSON, id string) (time.Time, bool) {
	for _, d := range r.Deleted {
		if d.ID == id {
			return d.DeletedAt, true
		}
	}
	return time.Time{}, false
}

// Postgres keeps microseconds: times sent by tests are already that precise.
func past(d time.Duration) time.Time { return time.Now().Add(-d).UTC().Truncate(time.Microsecond) }

func TestSyncKeepsTheLatestChange(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Work")
	if s.UpdatedAt.IsZero() {
		t.Fatalf("space without updated_at: %+v", s)
	}
	// An older or equally old copy loses: the server keeps its own.
	for _, at := range []time.Time{s.UpdatedAt.Add(-time.Hour), s.UpdatedAt} {
		r := f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "Old", Palette: 3, UpdatedAt: at}}})
		if got, _ := find(r, s.ID); got != s {
			t.Fatalf("older change applied at %v: %+v", at, got)
		}
	}
	// A later change wins and bumps the version for PATCH clients.
	later := time.Now().UTC().Truncate(time.Microsecond)
	r := f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: " Uni ", Palette: 3, Prompt: "exams", UpdatedAt: later}}})
	got, _ := find(r, s.ID)
	if got.Name != "Uni" || got.Palette != 3 || got.Prompt != "exams" || got.Version != s.Version+1 || got.UpdatedAt.After(time.Now()) || got.UpdatedAt.Before(s.UpdatedAt) {
		t.Fatalf("later change not applied: %+v", got)
	}
	// The same fields at a later time move only the time.
	again := f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "Uni", Palette: 3, Prompt: "exams", UpdatedAt: time.Now().UTC()}}})
	if same, _ := find(again, s.ID); same.Version != got.Version || !same.UpdatedAt.After(got.UpdatedAt) {
		t.Fatalf("unchanged fields bumped the version or kept the time: %+v", same)
	}
	// A space the server never saw is created with the client's ID and time.
	id, at := newUUID(), past(48*time.Hour)
	r = f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: id, Name: "Personal", Palette: 1, UpdatedAt: at}}})
	created, ok := find(r, id)
	if !ok || created.Name != "Personal" || created.Role != "owner" || created.Version != 1 || !created.UpdatedAt.Equal(at) {
		t.Fatalf("local space not uploaded: %+v", r.Spaces)
	}
	if read := parse[spaceJSON](t, f.call("GET", "/v1/spaces/"+id, nil, owner.AccessToken, 200)); read != created {
		t.Fatalf("uploaded space reads differently: %+v", read)
	}
	// A clock ahead counts as now, so that it can't win every later change.
	r = f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: id, Name: "Future", Palette: 1, UpdatedAt: time.Now().Add(24 * time.Hour)}}})
	if future, _ := find(r, id); future.Name != "Future" || future.UpdatedAt.After(time.Now().Add(time.Minute)) {
		t.Fatalf("future time not clamped: %+v", future)
	}
	if len(r.Spaces) != 2 || len(r.Deleted) != 0 || len(r.Rejected) != 0 {
		t.Fatalf("unexpected state: %+v", r)
	}
}

func TestSyncDeletions(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Work")
	// A deletion older than the server's last change is ignored.
	r := f.sync(owner.AccessToken, syncBody{Deleted: []tombstoneJSON{{ID: s.ID, DeletedAt: s.UpdatedAt.Add(-time.Minute)}}})
	if _, ok := find(r, s.ID); !ok || len(r.Deleted) != 0 {
		t.Fatalf("older deletion applied: %+v", r)
	}
	// A later one deletes the space and leaves its tombstone.
	deletedAt := time.Now().UTC().Truncate(time.Microsecond)
	r = f.sync(owner.AccessToken, syncBody{Deleted: []tombstoneJSON{{ID: s.ID, DeletedAt: deletedAt}}})
	if _, ok := find(r, s.ID); ok {
		t.Fatalf("deleted space still listed: %+v", r.Spaces)
	}
	if at, ok := tombstoned(r, s.ID); !ok || !at.Equal(deletedAt) {
		t.Fatalf("tombstone missing: %+v", r.Deleted)
	}
	f.call("GET", "/v1/spaces/"+s.ID, nil, owner.AccessToken, 404)
	// A copy changed before the deletion doesn't bring it back.
	r = f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "Work", Palette: 1, UpdatedAt: deletedAt.Add(-time.Second)}}})
	if _, ok := find(r, s.ID); ok {
		t.Fatalf("older copy resurrected the space: %+v", r.Spaces)
	}
	// A copy changed after it does, with the same ID.
	r = f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "Work again", Palette: 1, UpdatedAt: time.Now().UTC()}}})
	if back, ok := find(r, s.ID); !ok || back.Name != "Work again" || back.Role != "owner" {
		t.Fatalf("later copy not restored: %+v", r.Spaces)
	}
	if _, ok := tombstoned(r, s.ID); ok {
		t.Fatalf("tombstone survived the restore: %+v", r.Deleted)
	}
	// DELETE leaves a tombstone too, which other devices read in a sync.
	f.call("DELETE", "/v1/spaces/"+s.ID, nil, owner.AccessToken, 204)
	r = f.sync(owner.AccessToken, syncBody{})
	if _, ok := tombstoned(r, s.ID); !ok || len(r.Spaces) != 0 {
		t.Fatalf("DELETE left no tombstone: %+v", r)
	}
	// Deleting an ID the server never saw changes nothing.
	r = f.sync(owner.AccessToken, syncBody{Deleted: []tombstoneJSON{{ID: newUUID(), DeletedAt: time.Now()}}})
	if len(r.Deleted) != 1 {
		t.Fatalf("unknown deletion recorded: %+v", r.Deleted)
	}
	// Tombstones are pruned with the sessions after 90 days.
	if _, err := f.store.DB.Exec(`UPDATE space_tombstones SET deleted_at=now()-interval '91 days'`); err != nil {
		t.Fatal(err)
	}
	if err := f.store.PruneSessions(context.Background()); err != nil {
		t.Fatal(err)
	}
	if r = f.sync(owner.AccessToken, syncBody{}); len(r.Deleted) != 0 {
		t.Fatalf("old tombstones kept: %+v", r.Deleted)
	}
}

func TestSyncLeavesOtherAccountsAlone(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, stranger := f.account("stranger")
	s := f.space(owner.AccessToken, "Work")
	gone := f.space(owner.AccessToken, "Gone")
	f.call("DELETE", "/v1/spaces/"+gone.ID, nil, owner.AccessToken, 204)
	r := f.sync(stranger.AccessToken, syncBody{
		Spaces:  []syncSpaceJSON{{ID: s.ID, Name: "Taken", Palette: 1, UpdatedAt: time.Now()}, {ID: gone.ID, Name: "Revived", Palette: 1, UpdatedAt: time.Now()}},
		Deleted: []tombstoneJSON{},
	})
	if len(r.Spaces) != 0 || len(r.Deleted) != 0 || len(r.Rejected) != 2 {
		t.Fatalf("foreign IDs not rejected: %+v", r)
	}
	r = f.sync(stranger.AccessToken, syncBody{Deleted: []tombstoneJSON{{ID: s.ID, DeletedAt: time.Now()}}})
	if len(r.Rejected) != 1 || r.Rejected[0] != s.ID {
		t.Fatalf("foreign deletion not rejected: %+v", r)
	}
	if mine := f.sync(owner.AccessToken, syncBody{}); len(mine.Spaces) != 1 || mine.Spaces[0] != s || len(mine.Deleted) != 1 {
		t.Fatalf("owner's state changed by another account: %+v", mine)
	}
}

func TestSyncValidation(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	id := newUUID()
	now := time.Now().UTC().Format(time.RFC3339Nano)
	space := func(fields string) string { return `{"spaces":[` + fields + `],"deleted":[]}` }
	for _, body := range []string{
		space(`{"id":"not-a-uuid","name":"A","palette":1,"prompt":"","updated_at":"` + now + `"}`),
		space(`{"id":"` + id + `","name":" ","palette":1,"prompt":"","updated_at":"` + now + `"}`),
		space(`{"id":"` + id + `","name":"A","palette":8,"prompt":"","updated_at":"` + now + `"}`),
		space(`{"id":"` + id + `","name":"A\nB","palette":1,"prompt":"","updated_at":"` + now + `"}`),
		space(`{"id":"` + id + `","name":"A","palette":1,"prompt":""}`),
		space(`{"id":"` + id + `","name":"A","palette":1,"prompt":"","updated_at":"` + now + `","extra":1}`),
		`{"spaces":[{"id":"` + id + `","name":"A","palette":1,"prompt":"","updated_at":"` + now + `"}],"deleted":[{"id":"` + strings.ToUpper(id) + `","deleted_at":"` + now + `"}]}`,
		`{"spaces":[],"deleted":[{"id":"` + id + `"}]}`,
	} {
		f.callRaw("POST", "/v1/spaces/sync", body, owner.AccessToken, 400)
	}
	many := make([]syncSpaceJSON, 101)
	for i := range many {
		many[i] = syncSpaceJSON{ID: newUUID(), Name: "S", Palette: 1, UpdatedAt: time.Now()}
	}
	f.call("POST", "/v1/spaces/sync", syncBody{Spaces: many, Deleted: []tombstoneJSON{}}, owner.AccessToken, 400)
	// Five spaces with the longest prompts go through, well past 16 KiB.
	full := make([]syncSpaceJSON, 5)
	for i := range full {
		full[i] = syncSpaceJSON{ID: newUUID(), Name: fmt.Sprint("S", i), Palette: 1, Prompt: strings.Repeat("è", 10000), UpdatedAt: time.Now()}
	}
	if r := f.sync(owner.AccessToken, syncBody{Spaces: full}); len(r.Spaces) != 5 {
		t.Fatalf("long prompts not stored: %d", len(r.Spaces))
	}
	f.callRaw("POST", "/v1/spaces/sync", `{"spaces":[],"deleted":[],"pad":"`+strings.Repeat("a", 1024*1024)+`"}`, owner.AccessToken, 413)
	f.call("POST", "/v1/spaces/sync", syncBody{}, "", 401)
}

// A synchronization that changes nothing wakes no device; one that changes a
// space does.
func TestSyncNotifiesOnlyChanges(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	s := f.space(owner.AccessToken, "Work")
	ctx, cancel := context.WithCancel(context.Background())
	ready := f.store.Changes()
	done := make(chan struct{})
	go func() {
		defer close(done)
		f.store.Listen(ctx, testDSN(t, f.store), slog.New(slog.NewTextHandler(io.Discard, nil)))
	}()
	defer func() { cancel(); <-done }()
	select {
	case <-ready:
	case <-time.After(10 * time.Second):
		t.Fatal("listener not ready")
	}
	changes := f.store.Changes()
	f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "Old", Palette: 1, UpdatedAt: s.UpdatedAt.Add(-time.Hour)}}})
	select {
	case <-changes:
		t.Fatal("a sync without changes notified")
	case <-time.After(time.Second):
	}
	f.sync(owner.AccessToken, syncBody{Spaces: []syncSpaceJSON{{ID: s.ID, Name: "New", Palette: 1, UpdatedAt: time.Now()}}})
	select {
	case <-changes:
	case <-time.After(10 * time.Second):
		t.Fatal("a sync with changes did not notify")
	}
}

// Spaces from before synchronization keep their data and count as changed
// when the migration ran.
func TestMigrationAddsSyncTimes(t *testing.T) {
	s := unmigratedStore(t)
	ctx := context.Background()
	applyMigrations(t, s, "001_auth.sql", "002_collaboration.sql", "003_refresh_pruning.sql", "004_owner_only_spaces.sql")
	var owner, space string
	if err := s.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username) VALUES('owner@example.com','A','B','x','owner') RETURNING id::text`).Scan(&owner); err != nil {
		t.Fatal(err)
	}
	if err := s.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Team',1) RETURNING id::text`, owner).Scan(&space); err != nil {
		t.Fatal(err)
	}
	for range 2 {
		if err := postgres.Migrate(ctx, s.DB); err != nil {
			t.Fatal(err)
		}
	}
	var name string
	var updated time.Time
	if err := s.DB.QueryRow(`SELECT name,updated_at FROM spaces WHERE id=$1`, space).Scan(&name, &updated); err != nil || name != "Team" || updated.IsZero() {
		t.Fatalf("space lost in migration: %q %v %v", name, updated, err)
	}
}

func (f *fixture) callRaw(method, path, body, token string, status int) {
	f.t.Helper()
	req, err := http.NewRequest(method, f.server.URL+path, strings.NewReader(body))
	if err != nil {
		f.t.Fatal(err)
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+token)
	res, err := f.server.Client().Do(req)
	if err != nil {
		f.t.Fatal(err)
	}
	defer res.Body.Close()
	out, _ := io.ReadAll(res.Body)
	if res.StatusCode != status {
		f.t.Fatalf("%s %s: got %d want %d: %s", method, path, res.StatusCode, status, out)
	}
}
