package httpapi_test

import (
	"context"
	"fmt"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"io"
	"log/slog"
	"net/http/httptest"
	"testing"
	"time"
)

type projectWire struct {
	ID       string    `json:"id"`
	Space    string    `json:"space_id"`
	Name     string    `json:"name"`
	At       time.Time `json:"updated_at"`
	Base     int64     `json:"base_revision"`
	Revision int64     `json:"revision,omitempty"`
}
type deletionWire struct {
	ID       string    `json:"id"`
	At       time.Time `json:"deleted_at"`
	Base     int64     `json:"base_revision"`
	Revision int64     `json:"revision,omitempty"`
}
type outcomeWire struct {
	ID, Code string
	Project  *projectWire
	Deleted  *deletionWire
}
type deltaWire struct {
	Revision int64          `json:"revision"`
	Next     int64          `json:"next_since"`
	More     bool           `json:"more"`
	Projects []projectWire  `json:"projects"`
	Deleted  []deletionWire `json:"deleted"`
	Outcomes []outcomeWire  `json:"outcomes"`
	Spaces   syncJSON       `json:"spaces"`
}

func (f *fixture) content(token string, since int64, projects []projectWire, deleted []deletionWire) deltaWire {
	return parse[deltaWire](f.t, f.call("POST", "/v1/sync", map[string]any{"since": since, "projects": projects, "deleted": deleted}, token, 200))
}
func TestContentSyncRevisionsOutcomesAndRestore(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	id := newUUID()
	p := projectWire{ID: id, Space: space.ID, Name: "Plan", At: past(time.Minute)}
	first := f.content(a.AccessToken, 0, []projectWire{p}, nil)
	if len(first.Projects) != 1 || len(first.Outcomes) != 1 || first.Outcomes[0].Project == nil || first.Next != first.Revision {
		t.Fatalf("bad first delta: %+v", first)
	}
	retry := f.content(a.AccessToken, first.Next, []projectWire{p}, nil)
	if retry.Revision != first.Revision || len(retry.Projects) != 0 || retry.Outcomes[0].Project == nil {
		t.Fatalf("idempotent retry or independent outcome failed: %+v", retry)
	}
	p.Base = first.Projects[0].Revision
	p.Name = "Clock behind"
	p.At = past(time.Hour)
	updated := f.content(a.AccessToken, retry.Next, []projectWire{p}, nil)
	if updated.Outcomes[0].Project.Name != p.Name {
		t.Fatal("causal edit lost to clock")
	}
	// Older concurrent edit loses and is acknowledged even after its record left the pull window.
	p.Base = 0
	p.Name = "Old"
	p.At = past(2 * time.Hour)
	lost := f.content(a.AccessToken, updated.Next, []projectWire{p}, nil)
	if lost.Revision != updated.Revision || lost.Outcomes[0].Project.Name != "Clock behind" {
		t.Fatalf("old concurrent edit won: %+v", lost)
	}
	gone := f.content(a.AccessToken, lost.Next, nil, []deletionWire{{ID: id, At: past(time.Minute), Base: updated.Outcomes[0].Project.Revision}})
	if len(gone.Deleted) != 1 || gone.Outcomes[0].Deleted == nil {
		t.Fatal("deletion missing")
	}
	p.Base = gone.Deleted[0].Revision
	p.Name = "Restored"
	p.At = past(3 * time.Hour)
	restored := f.content(a.AccessToken, gone.Next, []projectWire{p}, nil)
	if restored.Outcomes[0].Project == nil || restored.Outcomes[0].Project.Name != "Restored" {
		t.Fatal("causal restore lost")
	}
	p.Base = restored.Outcomes[0].Project.Revision
	p.Name = "Future"
	p.At = time.Now().Add(24 * time.Hour)
	future := f.content(a.AccessToken, restored.Next, []projectWire{p}, nil)
	if future.Outcomes[0].Project.At.After(time.Now()) {
		t.Fatal("future clock not clamped")
	}
	// A lost response from a clock ahead must not overwrite an intervening causal edit on retry.
	next := p
	next.Base = future.Outcomes[0].Project.Revision
	next.Name = "Intervening"
	next.At = time.Now().UTC()
	intervening := f.content(a.AccessToken, future.Next, []projectWire{next}, nil)
	staleRetry := f.content(a.AccessToken, intervening.Next, []projectWire{p}, nil)
	if staleRetry.Revision != intervening.Revision || staleRetry.Outcomes[0].Project.Name != "Intervening" {
		t.Fatalf("future-clock retry overwrote a later edit: %+v", staleRetry)
	}

}
func TestContentPaginationAndAcknowledgementOutsidePage(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	var last projectWire
	for batch := 0; batch < 3; batch++ {
		var input []projectWire
		for i := 0; i < 180; i++ {
			last = projectWire{ID: newUUID(), Space: space.ID, Name: fmt.Sprintf("Project %d", batch*180+i), At: past(time.Minute)}
			input = append(input, last)
		}
		f.content(a.AccessToken, 0, input, nil)
	}
	first := f.content(a.AccessToken, 0, []projectWire{last}, nil)
	if len(first.Projects) != 500 || !first.More || first.Next >= first.Revision || first.Outcomes[0].Project == nil {
		t.Fatalf("bad first page: %+v", first)
	}
	second := f.content(a.AccessToken, first.Next, nil, nil)
	if len(second.Projects) != 40 || second.More || second.Next != second.Revision {
		t.Fatalf("bad final page: %+v", second)
	}
	seen := map[string]bool{}
	for _, p := range append(first.Projects, second.Projects...) {
		if seen[p.ID] {
			t.Fatal("duplicate page")
		}
		seen[p.ID] = true
	}
}
func TestConcurrentNamesAndSpaceTransfer(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	s1 := f.space(a.AccessToken, "Source")
	s2 := f.space(a.AccessToken, "Destination")
	original := projectWire{ID: newUUID(), Space: s1.ID, Name: "Charity dinner", At: past(time.Minute)}
	first := f.content(a.AccessToken, 0, []projectWire{original}, nil)
	duplicate := original
	duplicate.ID = newUUID()
	duplicate.Name = "CHARITY-dinner"
	joined := f.content(a.AccessToken, 0, []projectWire{duplicate}, nil)
	if len(joined.Projects) != 1 || joined.Outcomes[0].Code != "joined" || joined.Outcomes[0].Project.ID != original.ID {
		t.Fatalf("names didn't converge: %+v", joined)
	}
	retry := f.content(a.AccessToken, joined.Next, []projectWire{duplicate}, nil)
	if retry.Outcomes[0].Project.ID != original.ID || retry.Revision != joined.Revision {
		t.Fatal("alias retry changed identity")
	}
	original.Base = first.Projects[0].Revision
	original.Space = s2.ID
	original.At = time.Now().UTC()
	result := parse[deltaWire](t, f.call("POST", "/v1/sync", map[string]any{"since": 0, "projects": []projectWire{original}, "spaces": []any{}, "deleted_spaces": []map[string]any{{"id": s1.ID, "deleted_at": time.Now().UTC()}}}, a.AccessToken, 200))
	if len(result.Projects) != 1 || result.Projects[0].Space != s2.ID || len(result.Deleted) != 0 {
		t.Fatalf("transfer cascaded before movement: %+v", result)
	}
	// A later ordinary DELETE also emits tombstones for its contents.
	f.call("DELETE", "/v1/spaces/"+s2.ID, nil, a.AccessToken, 204)
	gone := f.content(a.AccessToken, result.Next, nil, nil)
	if len(gone.Deleted) != 1 || gone.Deleted[0].ID != original.ID {
		t.Fatalf("cascade left no tombstone: %+v", gone)
	}
	if _, err := f.store.DB.Exec(`UPDATE content_tombstones SET deleted_at=now()-interval '100 days'`); err != nil {
		t.Fatal(err)
	}
	if err := f.store.PruneSessions(context.Background()); err != nil {
		t.Fatal(err)
	}
	if len(f.content(a.AccessToken, 0, nil, nil).Deleted) != 1 {
		t.Fatal("old content tombstone pruned")
	}
}
func TestContentIsolationAndValidation(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	_, b := f.account("stranger")
	space := f.space(a.AccessToken, "Work")
	other := f.space(b.AccessToken, "Other")
	p := projectWire{ID: newUUID(), Space: space.ID, Name: "Private", At: past(time.Minute)}
	f.content(a.AccessToken, 0, []projectWire{p}, nil)
	p.Space = other.ID
	foreign := f.content(b.AccessToken, 0, []projectWire{p}, nil)
	if foreign.Outcomes[0].Code != "foreign_id" || foreign.Outcomes[0].Project != nil || len(foreign.Projects) != 0 {
		t.Fatal("foreign project leaked")
	}
	p.ID = newUUID()
	p.Space = space.ID
	invalid := f.content(b.AccessToken, 0, []projectWire{p}, nil)
	if invalid.Outcomes[0].Code != "invalid_space" {
		t.Fatal("foreign space accepted")
	}
	f.call("POST", "/v1/sync", map[string]any{"since": -1}, a.AccessToken, 400)
	p.ID = "invalid"
	f.call("POST", "/v1/sync", map[string]any{"projects": []projectWire{p}}, a.AccessToken, 400)
}

func TestDeviceRegistrationsAreSessionBound(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	// Device registration requires an explicitly configured push project, without making an FCM network call.
	server := httptest.NewServer(httpapi.NewWithOptions(f.store, slog.New(slog.NewTextHandler(io.Discard, nil)), httpapi.Options{PushProjectID: "pallino-dev"}))
	defer server.Close()
	pushFixture := &fixture{t, f.store, server}
	pushFixture.call("PUT", "/v1/devices/me", map[string]string{"token": "test-device"}, "", 401)
	pushFixture.call("PUT", "/v1/devices/me", map[string]string{"token": "test-device"}, a.AccessToken, 204)
	devices, err := f.store.PushDevices(context.Background())
	if err != nil || len(devices) != 1 {
		t.Fatalf("registration missing: %+v %v", devices, err)
	}
	pushFixture.call("POST", "/v1/auth/logout", nil, a.AccessToken, 204)
	devices, err = f.store.PushDevices(context.Background())
	if err != nil || len(devices) != 0 {
		t.Fatalf("revoked session kept its push destination: %+v %v", devices, err)
	}
}
