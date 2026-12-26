package httpapi_test

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino/cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino/cloud/internal/postgres"
)

// Phase 1: the protocol. One revision counter for the server, the ordered round with `until` and `page`, `kind`
// in deletions, capabilities and limits. Spaces and projects only: no new kind of content yet.
//
// Each test below is a description to write the body from: what is there, what is done, what must be true.
// "A and B" are devices or accounts; "since" is the cursor a device sends; "head" is the `revision` of an answer.

// One counter orders every write of the server; an account's head is the last revision that concerns it.
//
// Two accounts that share nothing. A creates a project, then B creates one, then A creates another.
//   - Each project's revision is greater than the one written before it, whoever wrote it.
//   - A's head is the revision of A's last project; B's head is the revision of B's project: a write of B does
//     not move A's head, and A's round from its cursor delivers nothing of B.
func TestRevisionsAreOneCounterForTheServer(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("alice")
	_, b := f.account("bruno")
	spaceA, spaceB := f.space(a.AccessToken, "A"), f.space(b.AccessToken, "B")
	first := f.round(a.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: spaceA.ID, Name: "One", At: past(time.Minute)}}})
	second := f.round(b.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: spaceB.ID, Name: "Two", At: past(time.Minute)}}})
	// B's write does not move A's head, and A's round delivers nothing of B.
	meanwhile := f.round(a.AccessToken, roundWire{Since: first.Next})
	if meanwhile.Revision != first.Revision || len(meanwhile.Projects) != 0 {
		t.Fatalf("a write of another account reached A: %+v", meanwhile)
	}
	mine := projectWire{ID: newUUID(), Space: spaceA.ID, Name: "Three", At: past(time.Minute)}
	third := f.round(a.AccessToken, roundWire{Since: first.Next, Projects: []projectWire{mine}})
	revisions := []int64{first.Outcomes[0].Project.Revision, second.Outcomes[0].Project.Revision, third.Outcomes[0].Project.Revision}
	if !(revisions[0] < revisions[1] && revisions[1] < revisions[2]) {
		t.Fatalf("revisions of three writes in a row are not in order: %v", revisions)
	}
	if third.Revision != revisions[2] || second.Revision != revisions[1] {
		t.Fatalf("heads %d and %d, want the revisions of each account's last write %d and %d", third.Revision, second.Revision, revisions[2], revisions[1])
	}
	if len(third.Projects) != 1 || third.Projects[0].ID != mine.ID {
		t.Fatalf("A's round delivered something else than its own project: %+v", third.Projects)
	}
}

// A round is paged by `page`, and the cursor moves only when the round is over.
//
// Server with Limits.PageRecords = 2. One account with 5 projects, pulling from since 0.
//   - The first answer has 2 projects, more = true, a non-empty page, next_since = 0 and until = head.
//   - Sending each page back (same since) delivers the rest: 2, then 1. The last has more = false, page = "",
//     next_since = until.
//   - Each of the 5 projects arrived exactly once, in order of revision.
//   - A round from the new cursor delivers nothing, with more = false and next_since = until = head.
func TestRoundPagesWithUntilAndPage(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 2 })
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	five := make([]projectWire, 5)
	for i := range five {
		five[i] = projectWire{ID: newUUID(), Space: space.ID, Name: fmt.Sprint("Project ", i), At: past(time.Minute)}
	}
	f.round(a.AccessToken, roundWire{Projects: five})
	first := f.round(a.AccessToken, roundWire{})
	if len(first.Projects) != 2 || !first.More || first.Page == "" || first.Next != 0 || first.Until != first.Revision {
		t.Fatalf("bad first page: %+v", first)
	}
	got := first.Projects
	page := first
	for _, want := range []int{2, 1} {
		page = f.round(a.AccessToken, roundWire{Page: page.Page})
		if len(page.Projects) != want || page.Until != first.Until {
			t.Fatalf("a page with %d projects and until %d, want %d and %d: %+v", len(page.Projects), page.Until, want, first.Until, page)
		}
		got = append(got, page.Projects...)
	}
	if page.More || page.Page != "" || page.Next != page.Until {
		t.Fatalf("the last page does not end the round: %+v", page)
	}
	seen := map[string]bool{}
	for i, p := range got {
		if seen[p.ID] || (i > 0 && p.Revision <= got[i-1].Revision) {
			t.Fatalf("projects delivered twice or out of order: %+v", got)
		}
		seen[p.ID] = true
	}
	for _, p := range five {
		if !seen[p.ID] {
			t.Fatalf("project %s never delivered: %+v", p.ID, got)
		}
	}
	after := f.round(a.AccessToken, roundWire{Since: page.Next})
	if len(after.Projects) != 0 || after.More || after.Next != after.Until || after.Until != after.Revision {
		t.Fatalf("the round from the new cursor is not empty and over: %+v", after)
	}
}

// Nothing changed during a round is skipped: it is delivered in the round or in the next one.
//
// PageRecords = 2, 5 projects, device A pulls from 0 and stops after the first page. Device B then renames the
// first project (already delivered to A) and creates a sixth.
//   - A's remaining pages keep the `until` of its first page, and end with next_since = that until.
//   - A's next round, from that cursor, delivers the renamed project and the sixth (each may also have arrived in
//     the first round: a device applies what it receives idempotently, by revision).
//   - Keeping, for each ID, the highest revision received over the two rounds, A holds the 6 projects as the
//     server has them.
func TestRoundSkipsNothingChangedMeanwhile(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 2 })
	_, a := f.account("owner")
	b := parse[tokensJSON](t, f.call("POST", "/v1/auth/login", map[string]string{"username": "owner", "password": testPassword}, "", 200))
	space := f.space(a.AccessToken, "Work")
	five := make([]projectWire, 5)
	for i := range five {
		five[i] = projectWire{ID: newUUID(), Space: space.ID, Name: fmt.Sprint("Project ", i), At: past(time.Hour)}
	}
	created := f.round(b.AccessToken, roundWire{Projects: five})
	held := map[string]projectWire{}
	keep := func(list []projectWire) {
		for _, p := range list {
			if p.Revision > held[p.ID].Revision {
				held[p.ID] = p
			}
		}
	}
	first := f.round(a.AccessToken, roundWire{})
	keep(first.Projects)
	// B renames the first project A received, and creates a sixth.
	renamed := first.Projects[0]
	renamed.Name, renamed.At, renamed.Base, renamed.Revision = "Renamed", past(time.Minute), renamed.Revision, 0
	sixth := projectWire{ID: newUUID(), Space: space.ID, Name: "Sixth", At: past(time.Minute)}
	f.round(b.AccessToken, roundWire{Since: created.Next, Projects: []projectWire{renamed, sixth}})
	page := first
	for page.More {
		page = f.round(a.AccessToken, roundWire{Page: page.Page})
		if page.Until != first.Until {
			t.Fatalf("until moved during the round: %d then %d", first.Until, page.Until)
		}
		keep(page.Projects)
	}
	if page.Next != first.Until {
		t.Fatalf("the round ended with next_since %d, want its until %d", page.Next, first.Until)
	}
	next := f.pull(a.AccessToken, page.Next)
	keep(next.Projects)
	var names []string
	for _, p := range next.Projects {
		names = append(names, p.Name)
	}
	if got := strings.Join(names, ","); !strings.Contains(got, "Renamed") || !strings.Contains(got, "Sixth") {
		t.Fatalf("the next round did not bring what changed meanwhile: %s", got)
	}
	server := f.pull(a.AccessToken, 0).Projects
	if len(held) != 6 || len(server) != 6 {
		t.Fatalf("device holds %d projects, server %d, want 6", len(held), len(server))
	}
	for _, p := range server {
		if h := held[p.ID]; h.Name != p.Name || h.Revision != p.Revision || h.Space != p.Space {
			t.Fatalf("device holds %+v, server %+v", h, p)
		}
	}
}

// Writes travel with any page, and their outcomes do not depend on the page.
//
// PageRecords = 2, 5 projects. The request that asks for the second page also carries a new project.
//   - Its answer has the outcome of that project ("settled", with its record) and the second page of the round.
//   - `until` is still that of the first page: the new project's revision is past it, and the next round brings it.
func TestRoundTakesWritesOnAnyPage(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 2 })
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	five := make([]projectWire, 5)
	for i := range five {
		five[i] = projectWire{ID: newUUID(), Space: space.ID, Name: fmt.Sprint("Project ", i), At: past(time.Minute)}
	}
	f.round(a.AccessToken, roundWire{Projects: five})
	first := f.round(a.AccessToken, roundWire{})
	extra := projectWire{ID: newUUID(), Space: space.ID, Name: "Extra", At: past(time.Minute)}
	second := f.round(a.AccessToken, roundWire{Page: first.Page, Projects: []projectWire{extra}})
	if len(second.Outcomes) != 1 || second.Outcomes[0].Code != "settled" || second.Outcomes[0].Project == nil || second.Outcomes[0].Project.Name != "Extra" {
		t.Fatalf("the write on the second page has no outcome of its own: %+v", second.Outcomes)
	}
	if len(second.Projects) != 2 || second.Projects[0].Revision <= first.Projects[1].Revision {
		t.Fatalf("not the second page of the round: %+v", second.Projects)
	}
	if second.Until != first.Until || second.Outcomes[0].Project.Revision <= second.Until {
		t.Fatalf("until %d (first %d), new project at %d: the new revision must be past until", second.Until, first.Until, second.Outcomes[0].Project.Revision)
	}
	page := second
	for page.More {
		page = f.round(a.AccessToken, roundWire{Page: page.Page})
	}
	next := f.pull(a.AccessToken, page.Next)
	found := false
	for _, p := range next.Projects {
		found = found || p.ID == extra.ID
	}
	if !found {
		t.Fatalf("the next round did not bring the project written on a page: %+v", next.Projects)
	}
}

// A page the server did not issue is an error of protocol.
//
//   - page = "nonsense", a valid base64url of something else, a page naming an unknown stage, a page longer than
//     512 characters: 400 invalid_input, and nothing in the same request is written.
//   - a negative since: 400 invalid_input.
func TestRoundRefusesAPageItDidNotIssue(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 1 })
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	f.round(a.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space.ID, Name: "One", At: past(time.Minute)}, {ID: newUUID(), Space: space.ID, Name: "Two", At: past(time.Minute)}}})
	issued := f.round(a.AccessToken, roundWire{})
	if !issued.More || issued.Page == "" {
		t.Fatalf("no page to start from: %+v", issued)
	}
	// What a page holds is the server's business; here it is changed only to name a stage that does not exist.
	raw, err := base64.RawURLEncoding.DecodeString(issued.Page)
	if err != nil {
		t.Fatalf("page %q is not base64url: %v", issued.Page, err)
	}
	var fields map[string]any
	if err = json.Unmarshal(raw, &fields); err != nil {
		t.Fatalf("page %q does not hold an object: %v", raw, err)
	}
	stage := false
	for k, v := range fields {
		if v == "projects" {
			fields[k], stage = "folders", true
		}
	}
	if !stage {
		t.Fatalf("no stage in the page %s", raw)
	}
	unknown, _ := json.Marshal(fields)
	for _, page := range []string{
		"nonsense",
		base64.RawURLEncoding.EncodeToString([]byte(`{"hello":"world"}`)),
		base64.RawURLEncoding.EncodeToString(unknown),
		issued.Page + strings.Repeat("A", 513-len(issued.Page)),
	} {
		written := projectWire{ID: newUUID(), Space: space.ID, Name: "Written " + newUUID()[:8], At: past(time.Minute)}
		refused := parse[map[string]map[string]string](t, f.call("POST", "/v1/sync", roundWire{Page: page, Projects: []projectWire{written}}, a.AccessToken, 400))
		if refused["error"]["code"] != "invalid_input" {
			t.Fatalf("page %q: %v", page, refused)
		}
		for _, p := range f.pull(a.AccessToken, 0).Projects {
			if p.ID == written.ID {
				t.Fatalf("a request refused for its page %q wrote a project", page)
			}
		}
	}
	f.call("POST", "/v1/sync", map[string]any{"since": -1}, a.AccessToken, 400)
}

// A deletion names its kind, and the answer says where the record was.
//
// One account, a space, two projects.
//   - Deleting the first with {"kind":"project", …} and the second with no kind both answer "settled" with
//     `deleted`: a missing kind is "project".
//   - In the answer's `deleted`, and in the outcomes, each has kind "project" and the space_id of the space.
//   - {"kind":"folder", …}: 400 invalid_input for the whole request.
//   - The same ID under two kinds in one request is fine (IDs are unique per kind); the same kind and ID twice is
//     400 invalid_input.
func TestDeletionsCarryTheirKind(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	one := projectWire{ID: newUUID(), Space: space.ID, Name: "One", At: past(time.Minute)}
	two := projectWire{ID: newUUID(), Space: space.ID, Name: "Two", At: past(time.Minute)}
	created := f.round(a.AccessToken, roundWire{Projects: []projectWire{one, two}})
	gone := f.round(a.AccessToken, roundWire{Since: created.Next, Deleted: []goneWire{
		{Kind: "project", ID: one.ID, At: time.Now().UTC(), Base: created.Outcomes[0].Project.Revision},
		{ID: two.ID, At: time.Now().UTC(), Base: created.Outcomes[1].Project.Revision},
	}})
	if len(gone.Outcomes) != 2 || len(gone.Deleted) != 2 {
		t.Fatalf("two deletions, %d outcomes and %d deleted: %+v", len(gone.Outcomes), len(gone.Deleted), gone)
	}
	for i, o := range gone.Outcomes {
		if o.Kind != "project" || o.Code != "settled" || o.Deleted == nil || o.Deleted.Kind != "project" || o.Deleted.Space != space.ID || o.Project != nil {
			t.Fatalf("outcome %d of a deletion: %+v %+v", i, o, o.Deleted)
		}
	}
	for _, d := range gone.Deleted {
		if d.Kind != "project" || d.Space != space.ID || (d.ID != one.ID && d.ID != two.ID) {
			t.Fatalf("a deletion without its kind or its space: %+v", d)
		}
	}
	id := newUUID()
	for _, body := range []map[string]any{
		{"deleted": []map[string]any{{"kind": "folder", "id": id, "deleted_at": time.Now().UTC()}}},
		{"deleted": []map[string]any{{"kind": "project", "id": id, "deleted_at": time.Now().UTC()}, {"id": id, "deleted_at": time.Now().UTC()}}},
		{"projects": []projectWire{{ID: id, Space: space.ID, Name: "Twice", At: past(time.Minute)}}, "deleted": []map[string]any{{"id": strings.ToUpper(id), "deleted_at": time.Now().UTC()}}},
	} {
		f.call("POST", "/v1/sync", body, a.AccessToken, 400)
	}
	// IDs are unique per kind: the same ID under two kinds is two records. It can be sent once the server takes a
	// second kind (phase 3).
	capabilities := parse[capabilitiesJSON](t, f.call("GET", "/v1/capabilities", nil, "", 200))
	if capabilities.has("note") {
		f.round(a.AccessToken, roundWire{Since: gone.Next, Deleted: []goneWire{{Kind: "project", ID: id, At: time.Now().UTC()}, {Kind: "note", ID: id, At: time.Now().UTC()}}})
	}
}

// A device with no cursor is sent no deletions: it has nothing to delete.
//
// One account creates and deletes a project.
//   - A round from since 0 has an empty `deleted`.
//   - A round from any cursor before the deletion has it.
func TestFirstRoundSendsNoDeletions(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	p := projectWire{ID: newUUID(), Space: space.ID, Name: "Short lived", At: past(time.Minute)}
	created := f.round(a.AccessToken, roundWire{Projects: []projectWire{p}})
	gone := f.round(a.AccessToken, roundWire{Since: created.Next, Deleted: []goneWire{{ID: p.ID, At: time.Now().UTC(), Base: created.Outcomes[0].Project.Revision}}})
	end := gone.Outcomes[0].Deleted.Revision
	if first := f.pull(a.AccessToken, 0); len(first.Deleted) != 0 || len(first.Projects) != 0 {
		t.Fatalf("a device with nothing received what to delete: %+v", first)
	}
	for since := int64(1); since < end; since++ {
		if got := f.pull(a.AccessToken, since).Deleted; len(got) != 1 || got[0].ID != p.ID {
			t.Fatalf("from cursor %d, before the deletion at %d: %+v", since, end, got)
		}
	}
	if got := f.pull(a.AccessToken, end).Deleted; len(got) != 0 {
		t.Fatalf("from the deletion's own revision: %+v", got)
	}
}

// The server says what it can do, and its limits.
//
// GET /v1/capabilities, without a token.
//   - sync.protocol is 2; sync.kinds holds "project" (and, as their phases land, "note" and "task");
//   - sync.sharing, sync.versions and sync.blobs are booleans, true from phases 2, 3 and 5 (blobs only when the
//     server has a place for images); sync.project_icons is true (migration 016), and so is sync.space_looks
//     (migration 017);
//   - sync.limits has every field of limitsDTO, equal to cloud.DefaultLimits; with other Options.Limits, those.
//   - push_project_id is still there.
//   - agent says how many keys an account may have, how long a key's page is, and the actions each kind may be
//     granted, in their order.
func TestCapabilitiesAnnounceSyncAndLimits(t *testing.T) {
	f := newFixture(t)
	raw := f.call("GET", "/v1/capabilities", nil, "", 200)
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(raw, &fields); err != nil || fields["push_project_id"] == nil {
		t.Fatalf("no push_project_id: %s", raw)
	}
	var agent struct {
		Keys    int                 `json:"keys"`
		Page    int                 `json:"page"`
		Actions map[string][]string `json:"actions"`
	}
	if err := json.Unmarshal(fields["agent"], &agent); err != nil || agent.Keys != 20 || agent.Page != 200 || len(agent.Actions) != 3 ||
		strings.Join(agent.Actions["project"], ",") != "read,create,rename,delete" ||
		strings.Join(agent.Actions["note"], ",") != "read,create,edit,organize,delete" ||
		strings.Join(agent.Actions["task"], ",") != "read,create,edit,complete,reschedule,delete" {
		t.Fatalf("agent capabilities: %s", fields["agent"])
	}
	c := parse[capabilitiesJSON](t, raw)
	if c.Sync.Protocol != 2 || !c.has("project") || c.Sync.Sharing == nil || !*c.Sync.Sharing || c.Sync.Versions == nil || c.Sync.Blobs == nil ||
		c.Sync.Icons == nil || !*c.Sync.Icons || c.Sync.Looks == nil || !*c.Sync.Looks {
		t.Fatalf("bad sync capabilities: %s", raw)
	}
	l := cloud.DefaultLimits
	want := limitsJSON{l.BodyBytes, l.Writes, l.PageRecords, l.PageBytes, l.NoteTitleChars, l.NoteTextBytes, l.NoteDataBytes, l.TaskDataBytes,
		l.NoteBlobs, l.BlobBytes, l.SpaceBlobBytes, l.SpaceMembers, l.SpaceInvitations, l.NoteVersions}
	if c.Sync.Limits != want {
		t.Fatalf("limits %+v, want %+v", c.Sync.Limits, want)
	}
	var limits map[string]json.RawMessage
	if err := json.Unmarshal(fields["sync"], &fields); err != nil || json.Unmarshal(fields["limits"], &limits) != nil || len(limits) != 14 {
		t.Fatalf("limits are not the 14 of the contract: %s", raw)
	}
	other := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords, o.Limits.Writes = 2, 7 })
	if c := parse[capabilitiesJSON](t, other.call("GET", "/v1/capabilities", nil, "", 200)); c.Sync.Limits.PageRecords != 2 || c.Sync.Limits.Writes != 7 {
		t.Fatalf("the server's own limits are not announced: %+v", c.Sync.Limits)
	}
}

// The limits of one request.
//
//   - A body of 3 MiB of valid JSON is accepted (the limit was 1 MiB); one past Limits.BodyBytes is 413
//     body_too_large.
//   - Limits.Writes + 1 records and deletions in one request, counted together across kinds: 400 invalid_input,
//     and nothing is written. Exactly Limits.Writes is fine.
//   - POST /v1/sync has a deadline of 60 seconds, not the 10 of the other routes: with a store that takes 12
//     seconds (a transaction holding the shared lock from the test), the request still answers 200.
func TestRoundLimits(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Work")
	l := cloud.DefaultLimits
	f.callRaw("POST", "/v1/sync", `{"since":0`+strings.Repeat(" ", 3<<20)+`}`, a.AccessToken, 200)
	f.callRaw("POST", "/v1/sync", `{"since":0`+strings.Repeat(" ", int(l.BodyBytes))+`}`, a.AccessToken, 413)
	writes := func(n int) roundWire {
		var r roundWire
		for i := 0; i < n; i++ {
			if i%2 == 0 {
				r.Projects = append(r.Projects, projectWire{ID: newUUID(), Space: space.ID, Name: fmt.Sprint("Project ", i), At: past(time.Minute)})
			} else {
				r.Deleted = append(r.Deleted, goneWire{ID: newUUID(), At: past(time.Minute)})
			}
		}
		return r
	}
	f.call("POST", "/v1/sync", writes(l.Writes+1), a.AccessToken, 400)
	if got := f.pull(a.AccessToken, 0).Projects; len(got) != 0 {
		t.Fatalf("a request over the limit wrote %d projects", len(got))
	}
	if r := f.round(a.AccessToken, writes(l.Writes)); len(r.Outcomes) != l.Writes {
		t.Fatalf("%d outcomes for %d writes", len(r.Outcomes), l.Writes)
	}
	// POST /v1/sync waits past the 10 seconds of the other routes for a store that is slow: here, the shared lock
	// held for 12 seconds.
	tx, err := f.store.DB.Begin()
	if err != nil {
		t.Fatal(err)
	}
	if _, err = tx.Exec(`SELECT pg_advisory_xact_lock(726155902)`); err != nil {
		t.Fatal(err)
	}
	release := time.AfterFunc(12*time.Second, func() { _ = tx.Commit() })
	defer release.Stop()
	started := time.Now()
	f.round(a.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space.ID, Name: "Patient", At: past(time.Minute)}}})
	if waited := time.Since(started); waited < 11*time.Second {
		t.Fatalf("the request did not wait for the lock: %v", waited)
	}
}

// Migration 009 keeps what devices already have.
//
// A database at 008 with two accounts, each with a space, projects, a project tombstone and a cursor at its
// head; one account's head is higher than the other's. Then every migration is applied.
//   - A round of each account from its old cursor, with its old epoch, answers 200 with nothing to deliver: no
//     reset, no project delivered twice.
//   - The next write of the account with the LOWER head takes a revision higher than the other account's head.
//   - Each account's project tombstone from before is still delivered to a device of that account whose cursor is
//     before it, and to nobody else.
//   - Sending again a project that was deleted before the migration, with an older time, still loses to its
//     tombstone.
func TestMigrationToSharedRevisionsKeepsCursors(t *testing.T) {
	store := unmigratedStore(t)
	ctx := context.Background()
	applyMigrations(t, store, "001_auth.sql", "002_collaboration.sql", "003_refresh_pruning.sql", "004_owner_only_spaces.sql",
		"005_space_sync.sql", "006_account_deletion.sql", "007_incremental_sync.sql", "008_sync_epoch.sql")
	type account struct {
		id, space, epoch, token string
		head                    int64
		live, dead              string
		deadAt                  time.Time
		deadRevision            int64
	}
	// A: projects at 2 and 5, a project deleted at 8, head 10. B: a project at 1, one deleted at 3, head 4.
	setup := func(name string, live, dead, head int64) *account {
		x := &account{head: head, live: newUUID(), dead: newUUID(), deadRevision: dead, deadAt: past(time.Hour)}
		exec := func(query string, args ...any) {
			t.Helper()
			if _, err := store.DB.Exec(query, args...); err != nil {
				t.Fatalf("%s: %v", query, err)
			}
		}
		if err := store.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username,revision) VALUES($1||'@example.com','A','B','x',$1,$2) RETURNING id::text,sync_epoch::text`, name, head).Scan(&x.id, &x.epoch); err != nil {
			t.Fatal(err)
		}
		if err := store.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Space',1) RETURNING id::text`, x.id).Scan(&x.space); err != nil {
			t.Fatal(err)
		}
		exec(`INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,$3,'owner')`, x.space, x.id, name)
		exec(`INSERT INTO projects(id,owner_id,space_id,name,name_key,updated_at,revision) VALUES($1,$2,$3,'Live','live',now()-interval '2 hours',$4)`, x.live, x.id, x.space, live)
		if name == "alice" {
			exec(`INSERT INTO projects(id,owner_id,space_id,name,name_key,updated_at,revision) VALUES(gen_random_uuid(),$1,$2,'Other','other',now()-interval '2 hours',5)`, x.id, x.space)
		}
		exec(`INSERT INTO content_tombstones(kind,id,owner_id,deleted_at,revision) VALUES('project',$1,$2,$3,$4)`, x.dead, x.id, x.deadAt, dead)
		return x
	}
	a, b := setup("alice", 2, 8, 10), setup("bruno", 1, 3, 4)
	for range 2 {
		if err := postgres.Migrate(ctx, store.DB); err != nil {
			t.Fatal(err)
		}
	}
	server := httptest.NewServer(httpapi.New(store, slog.New(slog.NewTextHandler(io.Discard, nil))))
	t.Cleanup(server.Close)
	f := &fixture{t, store, server}
	for _, x := range []*account{a, b} {
		tokens, err := store.IssueSession(ctx, x.id, "x")
		if err != nil {
			t.Fatal(err)
		}
		x.token = tokens.AccessToken
		r := f.round(x.token, roundWire{Since: x.head, Epoch: x.epoch})
		if r.Epoch != x.epoch || r.Revision != x.head || len(r.Projects) != 0 || len(r.Deleted) != 0 || r.More {
			t.Fatalf("a device at its head before the migration has something to do after it: %+v", r)
		}
	}
	written := f.round(b.token, roundWire{Since: b.head, Epoch: b.epoch, Projects: []projectWire{{ID: newUUID(), Space: b.space, Name: "New", At: past(time.Minute)}}})
	if rev := written.Outcomes[0].Project.Revision; rev <= a.head {
		t.Fatalf("B's next revision %d is not past A's head %d", rev, a.head)
	}
	// Each tombstone from before reaches a device of its account with a cursor before it, and nobody else.
	for _, c := range []struct {
		x    *account
		want string
	}{{a, a.dead}, {b, b.dead}} {
		got := f.pull(c.x.token, 1).Deleted
		if len(got) != 1 || got[0].ID != c.want || got[0].Kind != "project" {
			t.Fatalf("deletions from cursor 1: %+v, want only %s", got, c.want)
		}
	}
	// A project deleted before the migration, sent again with an older time, still loses to its tombstone.
	again := f.round(a.token, roundWire{Since: a.head, Projects: []projectWire{{ID: a.dead, Space: a.space, Name: "Back", At: a.deadAt.Add(-time.Minute)}}})
	if o := again.Outcomes[0]; o.Code != "settled" || o.Project != nil || o.Deleted == nil || o.Deleted.Revision != a.deadRevision {
		t.Fatalf("an older copy came back over its tombstone: %+v %+v", o, o.Deleted)
	}
	if again.Revision != a.head {
		t.Fatalf("a write that lost took a revision: head %d, was %d", again.Revision, a.head)
	}
}

// The tests of today that the new protocol changes are listed in docs/TESTS.md, "Test esistenti che cambiano":
// TestContentPaginationAndAcknowledgementOutsidePage reads next_since page by page and has to follow `page`.

// capabilitiesJSON is GET /v1/capabilities as a client reads it.
type capabilitiesJSON struct {
	PushProjectID string `json:"push_project_id"`
	Sync          struct {
		Protocol int        `json:"protocol"`
		Kinds    []string   `json:"kinds"`
		Sharing  *bool      `json:"sharing"`
		Versions *bool      `json:"versions"`
		Blobs    *bool      `json:"blobs"`
		Icons    *bool      `json:"project_icons"`
		Looks    *bool      `json:"space_looks"`
		Limits   limitsJSON `json:"limits"`
	} `json:"sync"`
}

type limitsJSON struct {
	BodyBytes        int64 `json:"body_bytes"`
	Writes           int   `json:"writes"`
	PageRecords      int   `json:"page_records"`
	PageBytes        int64 `json:"page_bytes"`
	NoteTitleChars   int   `json:"note_title_chars"`
	NoteTextBytes    int64 `json:"note_text_bytes"`
	NoteDataBytes    int   `json:"note_data_bytes"`
	TaskDataBytes    int   `json:"task_data_bytes"`
	NoteBlobs        int   `json:"note_blobs"`
	BlobBytes        int64 `json:"blob_bytes"`
	SpaceBlobBytes   int64 `json:"space_blob_bytes"`
	SpaceMembers     int   `json:"space_members"`
	SpaceInvitations int   `json:"space_invitations"`
	NoteVersions     int   `json:"note_versions"`
}

// has reports whether the server takes a kind of content in POST /v1/sync.
func (c capabilitiesJSON) has(kind string) bool {
	for _, k := range c.Sync.Kinds {
		if k == kind {
			return true
		}
	}
	return false
}
