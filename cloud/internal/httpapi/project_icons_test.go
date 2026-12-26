package httpapi_test

import (
	"context"
	"io"
	"io/fs"
	"log/slog"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
	"github.com/GabrieleGroppo/pallino-cloud/migrations"
)

// icon is an icon sent or expected: the key, or "" for none.
func icon(key string) *string { return &key }

// iconOf says what an icon is, for a message: its key in quotes, or null.
func iconOf(p *string) string {
	if p == nil {
		return "null"
	}
	return `"` + *p + `"`
}

// A project's icon travels with it, to every member of its space, and changing it alone is an edit.
//
// The owner and Anna share a space. The owner creates "Thesis" with the icon "school".
//   - Its outcome carries "school", and Anna's pull receives the project with "school".
//   - Sending the same name and icon again from that revision changes nothing: same revision, nothing delivered.
//   - Sending only another icon, "book", from that revision is accepted: a new revision, and Anna receives "book"
//     with the same name.
//   - Sending "" leaves the project with no icon: Anna receives "", not null.
func TestProjectIconTravels(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna")
	owner, anna := tokens[0], tokens[1]
	start := f.pull(anna, 0).Next
	p := projectWire{ID: newUUID(), Space: space, Name: "Thesis", Icon: icon("school"), At: past(time.Hour)}
	made := f.round(owner, roundWire{Projects: []projectWire{p}}).Outcomes[0]
	if made.Code != "settled" || made.Project == nil || iconOf(made.Project.Icon) != `"school"` {
		t.Fatalf("creation: %+v", made)
	}
	got := f.pull(anna, start)
	if len(got.Projects) != 1 || got.Projects[0].Name != "Thesis" || iconOf(got.Projects[0].Icon) != `"school"` {
		t.Fatalf("Anna received %+v", got.Projects)
	}
	p.Base = made.Project.Revision
	again := f.round(owner, roundWire{Since: got.Next, Projects: []projectWire{p}})
	if again.Outcomes[0].Project == nil || again.Outcomes[0].Project.Revision != p.Base || len(f.pull(anna, got.Next).Projects) != 0 {
		t.Fatalf("the same icon again was an edit: %+v", again.Outcomes[0])
	}
	p.Icon, p.At = icon("book"), past(time.Minute)
	changed := f.round(owner, roundWire{Projects: []projectWire{p}}).Outcomes[0]
	if changed.Project == nil || changed.Project.Revision <= p.Base || iconOf(changed.Project.Icon) != `"book"` || changed.Project.Name != "Thesis" {
		t.Fatalf("a new icon alone: %+v", changed)
	}
	moved := f.pull(anna, got.Next)
	if len(moved.Projects) != 1 || iconOf(moved.Projects[0].Icon) != `"book"` || moved.Projects[0].Name != "Thesis" {
		t.Fatalf("Anna received %+v", moved.Projects)
	}
	p.Base, p.Icon, p.At = changed.Project.Revision, icon(""), time.Now().UTC()
	f.round(owner, roundWire{Projects: []projectWire{p}})
	if none := f.pull(anna, moved.Next).Projects; len(none) != 1 || iconOf(none[0].Icon) != `""` {
		t.Fatalf("no icon reached Anna as %+v", none)
	}
}

// A client that doesn't know icons keeps the one there is, and a project it makes has none known.
//
// The owner creates "Travel" with the icon "travel". An earlier client, which sends no icon, renames it "Trips"
// from its revision; then it sends `"icon": null`, which says the same.
//   - Each outcome, and the pull from 0, carry the new name with "travel".
//   - A project the earlier client creates has icon null, in its outcome and in the pull: present, and null.
func TestProjectWithoutIconKeepsIt(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Home").ID
	p := projectWire{ID: newUUID(), Space: space, Name: "Travel", Icon: icon("travel"), At: past(time.Hour)}
	made := f.round(a.AccessToken, roundWire{Projects: []projectWire{p}}).Outcomes[0]
	earlier := projectWire{ID: p.ID, Space: space, Name: "Trips", At: past(time.Minute), Base: made.Project.Revision}
	renamed := f.round(a.AccessToken, roundWire{Projects: []projectWire{earlier}}).Outcomes[0]
	if renamed.Project == nil || renamed.Project.Name != "Trips" || iconOf(renamed.Project.Icon) != `"travel"` {
		t.Fatalf("a rename without an icon: %+v", renamed)
	}
	null := map[string]any{"id": p.ID, "space_id": space, "name": "Journeys", "icon": nil, "updated_at": time.Now().UTC(), "base_revision": renamed.Project.Revision}
	answer := parse[answerWire](t, f.call("POST", "/v1/sync", map[string]any{"projects": []any{null}}, a.AccessToken, 200))
	if o := answer.Outcomes[0]; o.Project == nil || o.Project.Name != "Journeys" || iconOf(o.Project.Icon) != `"travel"` {
		t.Fatalf("a rename with a null icon: %+v", o)
	}
	old := projectWire{ID: newUUID(), Space: space, Name: "Garden", At: past(time.Minute)}
	if o := f.round(a.AccessToken, roundWire{Projects: []projectWire{old}}).Outcomes[0]; o.Project == nil || o.Project.Icon != nil {
		t.Fatalf("a project made without an icon: %+v", o)
	}
	all := f.pull(a.AccessToken, 0).Projects
	if len(all) != 2 {
		t.Fatalf("pulled %+v", all)
	}
	for _, got := range all {
		want := map[string]string{"Journeys": `"travel"`, "Garden": "null"}[got.Name]
		if iconOf(got.Icon) != want {
			t.Errorf("%s pulled with icon %s, want %s", got.Name, iconOf(got.Icon), want)
		}
	}
}

// An icon is part of the project, and follows the one rule of conflicts: no field of a losing write is kept.
//
// The owner and Anna share a space and hold "Plan" with "idea". Anna changes its icon to "chart" from that
// revision. The owner, who has not seen it, renames it "Big plan" with "idea", written earlier than Anna's change,
// from the same first revision.
//   - The owner's outcome is "settled" with "Plan" and "chart": its rename is lost with its icon.
//   - The owner then renames it from the revision it was told, keeping no icon of its own (an earlier client): the
//     project is "Big plan" with "chart".
func TestProjectIconFollowsTheConflictRule(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna")
	owner, anna := tokens[0], tokens[1]
	p := projectWire{ID: newUUID(), Space: space, Name: "Plan", Icon: icon("idea"), At: past(2 * time.Hour)}
	first := f.round(owner, roundWire{Projects: []projectWire{p}}).Outcomes[0].Project
	hers := projectWire{ID: p.ID, Space: space, Name: "Plan", Icon: icon("chart"), At: past(time.Minute), Base: first.Revision}
	f.round(anna, roundWire{Projects: []projectWire{hers}})
	mine := projectWire{ID: p.ID, Space: space, Name: "Big plan", Icon: icon("idea"), At: past(time.Hour), Base: first.Revision}
	lost := f.round(owner, roundWire{Projects: []projectWire{mine}}).Outcomes[0]
	if lost.Code != "settled" || lost.Project == nil || lost.Project.Name != "Plan" || iconOf(lost.Project.Icon) != `"chart"` {
		t.Fatalf("the older write: %+v", lost)
	}
	again := projectWire{ID: p.ID, Space: space, Name: "Big plan", At: time.Now().UTC(), Base: lost.Project.Revision}
	won := f.round(owner, roundWire{Projects: []projectWire{again}}).Outcomes[0]
	if won.Project == nil || won.Project.Name != "Big plan" || iconOf(won.Project.Icon) != `"chart"` {
		t.Fatalf("the rename from the revision told: %+v", won)
	}
}

// An icon that is not a key makes the record invalid, alone.
//
// One request with a project whose icon is each of "School", "a b", "2fa" and a key of 33 characters, and a valid
// project with "travel".
//   - Each bad one is "invalid" with reason "icon", with no record, and is not saved; the valid one is "settled".
func TestProjectIconInvalid(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Home").ID
	var projects []projectWire
	for i, bad := range []string{"School", "a b", "2fa", "a" + strings.Repeat("b", 32)} {
		projects = append(projects, projectWire{ID: newUUID(), Space: space, Name: "Bad " + string(rune('A'+i)), Icon: icon(bad), At: past(time.Minute)})
	}
	projects = append(projects, projectWire{ID: newUUID(), Space: space, Name: "Good", Icon: icon("travel"), At: past(time.Minute)})
	r := f.round(a.AccessToken, roundWire{Projects: projects})
	for i, o := range r.Outcomes[:4] {
		if o.Code != "invalid" || o.Reason != "icon" || o.Project != nil {
			t.Errorf("icon %q: %+v", *projects[i].Icon, o)
		}
	}
	if o := r.Outcomes[4]; o.Code != "settled" || o.Project == nil || iconOf(o.Project.Icon) != `"travel"` {
		t.Errorf("the valid one: %+v", o)
	}
	if got := f.pull(a.AccessToken, 0).Projects; len(got) != 1 || got[0].Name != "Good" {
		t.Fatalf("saved: %+v", got)
	}
}

// A key reads and writes a project's icon as a phone does, with the action rename for a change.
//
// The owner makes a key with project read, create and rename in its space.
//   - It creates "Exams" with "school": 201 with "school"; "Notes" without an icon: icon null.
//   - PATCH with only "icon": "book" keeps the name; with only "name" keeps the icon; with neither, 200 and the
//     same revision.
//   - An icon that is not a key is 400 invalid_input, field "icon", and nothing changes.
//   - The listing has the icons, and the owner's phone receives them.
func TestKeyProjectIcons(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Uni").ID
	k := f.key(a.AccessToken, grant(space, "project:read,create,rename"))
	exams := parse[agentProjectJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/projects", map[string]any{"name": "Exams", "icon": "school"}, k.Secret, 201))
	plain := parse[agentProjectJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/projects", map[string]any{"name": "Notes"}, k.Secret, 201))
	if iconOf(exams.Icon) != `"school"` || plain.Icon != nil {
		t.Fatalf("made %+v and %+v", exams, plain)
	}
	book := parse[agentProjectJSON](t, f.call("PATCH", "/v1/agent/projects/"+exams.ID, map[string]any{"icon": "book"}, k.Secret, 200))
	if book.Name != "Exams" || iconOf(book.Icon) != `"book"` || book.Revision <= exams.Revision {
		t.Fatalf("a new icon: %+v", book)
	}
	renamed := parse[agentProjectJSON](t, f.call("PATCH", "/v1/agent/projects/"+exams.ID, map[string]any{"name": "Exams 2027", "revision": book.Revision}, k.Secret, 200))
	if renamed.Name != "Exams 2027" || iconOf(renamed.Icon) != `"book"` {
		t.Fatalf("a new name: %+v", renamed)
	}
	if same := parse[agentProjectJSON](t, f.call("PATCH", "/v1/agent/projects/"+exams.ID, map[string]any{}, k.Secret, 200)); same.Revision != renamed.Revision || same.Name != renamed.Name {
		t.Fatalf("an empty change: %+v", same)
	}
	f.denied("PATCH", "/v1/agent/projects/"+exams.ID, map[string]any{"icon": "Book"}, k.Secret, 400, "invalid_input", "icon")
	f.denied("POST", "/v1/agent/spaces/"+space+"/projects", map[string]any{"name": "Trips", "icon": "plane trip"}, k.Secret, 400, "invalid_input", "icon")
	list := parse[struct {
		Projects []agentProjectJSON `json:"projects"`
	}](t, f.call("GET", "/v1/agent/spaces/"+space+"/projects", nil, k.Secret, 200)).Projects
	if len(list) != 2 || list[0].Name != "Exams 2027" || iconOf(list[0].Icon) != `"book"` || list[1].Icon != nil {
		t.Fatalf("listed %+v", list)
	}
	for _, p := range f.pull(a.AccessToken, 0).Projects {
		if want := map[string]string{"Exams 2027": `"book"`, "Notes": "null"}[p.Name]; iconOf(p.Icon) != want {
			t.Errorf("the phone received %s with %s, want %s", p.Name, iconOf(p.Icon), want)
		}
	}
}

// Migration 016 keeps every project, with no icon known, and a build that needs it refuses a database without it.
//
// A database at 015 with an account, its space and a project "Tesi" at the account's head.
//   - Store.Ready fails before 016 and passes after it; applying the migrations twice is the same as once.
//   - A device of the account pulling from 0 receives "Tesi" with icon null.
//   - An earlier client renaming it keeps icon null; a client that knows icons then gives it "school".
func TestMigrationToProjectIconsKeepsProjects(t *testing.T) {
	store := unmigratedStore(t)
	ctx := context.Background()
	names, err := fs.Glob(migrations.Files, "*.sql")
	if err != nil {
		t.Fatal(err)
	}
	var before []string
	for _, name := range names {
		if name < "016" {
			before = append(before, name)
		}
	}
	applyMigrations(t, store, before...)
	var user, space, project string
	if err = store.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username,revision) VALUES('alice@example.com','A','B','x','alice',1) RETURNING id::text`).Scan(&user); err != nil {
		t.Fatal(err)
	}
	if err = store.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Uni',1) RETURNING id::text`, user).Scan(&space); err != nil {
		t.Fatal(err)
	}
	project = newUUID()
	for _, q := range []struct {
		sql  string
		args []any
	}{
		{`INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,'alice','owner')`, []any{space, user}},
		{`INSERT INTO projects(id,created_by,space_id,name,name_key,updated_at,revision) VALUES($1,$2,$3,'Tesi','tesi',now()-interval '1 hour',1)`, []any{project, user, space}},
		{`UPDATE sync_counter SET revision=1`, nil},
	} {
		if _, err = store.DB.Exec(q.sql, q.args...); err != nil {
			t.Fatalf("%s: %v", q.sql, err)
		}
	}
	if store.Ready(ctx) == nil {
		t.Fatal("Ready passed on a database without migration 016")
	}
	for range 2 {
		if err = postgres.Migrate(ctx, store.DB); err != nil {
			t.Fatal(err)
		}
	}
	if err = store.Ready(ctx); err != nil {
		t.Fatalf("Ready after 016: %v", err)
	}
	server := documented(t, httptest.NewServer(httpapi.New(store, slog.New(slog.NewTextHandler(io.Discard, nil)))))
	t.Cleanup(server.Close)
	f := &fixture{t, store, server}
	tokens, err := store.IssueSession(ctx, user, "x")
	if err != nil {
		t.Fatal(err)
	}
	got := f.pull(tokens.AccessToken, 0)
	if len(got.Projects) != 1 || got.Projects[0].ID != project || got.Projects[0].Name != "Tesi" || got.Projects[0].Icon != nil {
		t.Fatalf("after 016: %+v", got.Projects)
	}
	p := projectWire{ID: project, Space: space, Name: "Thesis", At: past(time.Minute), Base: got.Projects[0].Revision}
	renamed := f.round(tokens.AccessToken, roundWire{Since: got.Next, Projects: []projectWire{p}}).Outcomes[0].Project
	if renamed == nil || renamed.Name != "Thesis" || renamed.Icon != nil {
		t.Fatalf("an earlier client's rename: %+v", renamed)
	}
	p.Icon, p.Base, p.At = icon("school"), renamed.Revision, time.Now().UTC()
	if given := f.round(tokens.AccessToken, roundWire{Projects: []projectWire{p}}).Outcomes[0].Project; given == nil || iconOf(given.Icon) != `"school"` {
		t.Fatalf("the first icon: %+v", given)
	}
}
