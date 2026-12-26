package httpapi_test

import (
	"crypto/sha256"
	"encoding/json"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
)

// The contract of API keys (docs/API.md, "Chiavi API"), as a program that holds one reads it: these are the tests'
// own types, never the server's DTOs.

type grantJSON struct {
	SpaceID string              `json:"space_id"`
	Actions map[string][]string `json:"actions"`
}

type keyJSON struct {
	ID         string      `json:"id"`
	Name       string      `json:"name"`
	CreatedAt  time.Time   `json:"created_at"`
	ExpiresAt  *time.Time  `json:"expires_at"`
	LastUsedAt *time.Time  `json:"last_used_at"`
	Expired    bool        `json:"expired"`
	Grants     []grantJSON `json:"grants"`
	Secret     string      `json:"secret"`
}

type agentSpaceJSON struct {
	ID           string              `json:"id"`
	Name         string              `json:"name"`
	Role         string              `json:"role"`
	MembershipID string              `json:"membership_id"`
	Members      []map[string]string `json:"members"`
	Actions      map[string][]string `json:"actions"`
}

type agentProjectJSON struct {
	ID       string  `json:"id"`
	SpaceID  string  `json:"space_id"`
	Name     string  `json:"name"`
	Icon     *string `json:"icon"`
	Revision int64   `json:"revision"`
}

type agentNoteJSON struct {
	ID        string   `json:"id"`
	SpaceID   string   `json:"space_id"`
	ProjectID *string  `json:"project_id"`
	Type      string   `json:"type"`
	Title     string   `json:"title"`
	Body      *string  `json:"body"`
	Pinned    bool     `json:"pinned"`
	Archived  bool     `json:"archived"`
	Tags      []string `json:"tags"`
	Revision  int64    `json:"revision"`
	UpdatedBy *string  `json:"updated_by"`
}

type agentTaskJSON struct {
	ID              string          `json:"id"`
	SpaceID         string          `json:"space_id"`
	ProjectID       *string         `json:"project_id"`
	NoteID          *string         `json:"note_id"`
	ParentID        *string         `json:"parent_id"`
	Title           string          `json:"title"`
	Due             *string         `json:"due"`
	Time            string          `json:"time"`
	Prio            int             `json:"prio"`
	DurationMinutes *int            `json:"duration_minutes"`
	Tags            []string        `json:"tags"`
	Done            bool            `json:"done"`
	Recurrence      *map[string]any `json:"recurrence"`
	Habit           *map[string]int `json:"habit"`
	Revision        int64           `json:"revision"`
	UpdatedBy       *string         `json:"updated_by"`
}

type errorJSON struct {
	Error struct {
		Code  string `json:"code"`
		Field string `json:"field"`
	} `json:"error"`
}

// grant is what a key may do in a space: "note:read,create" grants read and create on notes.
func grant(space string, kinds ...string) grantJSON {
	g := grantJSON{SpaceID: space, Actions: map[string][]string{}}
	for _, k := range kinds {
		kind, actions, _ := strings.Cut(k, ":")
		g.Actions[kind] = strings.Split(actions, ",")
	}
	return g
}

// key makes a key of the account with the test password, and returns it with its secret.
func (f *fixture) key(token string, grants ...grantJSON) keyJSON {
	f.t.Helper()
	if grants == nil {
		grants = []grantJSON{}
	}
	return parse[keyJSON](f.t, f.call("POST", "/v1/keys", map[string]any{"name": "Assistant", "password": testPassword, "grants": grants}, token, 201))
}

// denied is a call that has to fail with that status, code and, when not empty, field.
func (f *fixture) denied(method, path string, body any, token string, status int, code, field string) {
	f.t.Helper()
	e := parse[errorJSON](f.t, f.call(method, path, body, token, status))
	if e.Error.Code != code || (field != "" && e.Error.Field != field) {
		f.t.Fatalf("%s %s: code %q field %q, want %q %q", method, path, e.Error.Code, e.Error.Field, code, field)
	}
}

// A key is made with the password, shown once, kept as its digest, listed without its secret, and revoked.
//
// The owner of a space makes a key that may read its notes.
//   - A wrong password is 401 invalid_credentials, and no key is made; without a session it is 401.
//   - 201 with the key, its grants and its secret, which starts with "pallino_"; the server keeps the SHA-256 of the
//     secret, and nothing else of it.
//   - GET /v1/keys lists it, newest first, without secret; another account does not see it.
//   - The key answers on /v1/agent/spaces, and last_used_at is set.
//   - DELETE /v1/keys/{key}: 204; the key's next request is 401, the list is empty, a second DELETE is 404.
func TestKeyIsMadeShownOnceAndRevoked(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, other := f.account("other")
	space := f.space(owner.AccessToken, "Home").ID
	body := map[string]any{"name": " Claude ", "password": "not the password", "grants": []grantJSON{grant(space, "note:read")}}
	f.denied("POST", "/v1/keys", body, owner.AccessToken, 401, "invalid_credentials", "")
	f.call("POST", "/v1/keys", body, "", 401)
	body["password"] = testPassword
	k := parse[keyJSON](t, f.call("POST", "/v1/keys", body, owner.AccessToken, 201))
	if !strings.HasPrefix(k.Secret, "pallino_") || len(k.Secret) != len("pallino_")+43 || k.Name != "Claude" || k.ExpiresAt != nil || k.LastUsedAt != nil {
		t.Fatalf("created: %+v", k)
	}
	if len(k.Grants) != 1 || k.Grants[0].SpaceID != space || strings.Join(k.Grants[0].Actions["note"], ",") != "read" {
		t.Fatalf("grants: %+v", k.Grants)
	}
	digest := sha256.Sum256([]byte(k.Secret))
	var stored int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM api_keys WHERE digest=$1 AND name='Claude'`, digest[:]).Scan(&stored); err != nil || stored != 1 {
		t.Fatalf("the digest of the secret is not what is kept: %d %v", stored, err)
	}
	var leaked bool
	if err := f.store.DB.QueryRow(`SELECT EXISTS(SELECT 1 FROM api_keys k WHERE position($1 in row_to_json(k)::text)>0)`, strings.TrimPrefix(k.Secret, "pallino_")).Scan(&leaked); err != nil || leaked {
		t.Fatalf("the secret is kept: %v %v", leaked, err)
	}
	second := f.key(owner.AccessToken)
	list := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, owner.AccessToken, 200))
	if len(list) != 2 || list[0].ID != second.ID || list[1].ID != k.ID || list[0].Secret != "" || list[1].Secret != "" {
		t.Fatalf("list: %+v", list)
	}
	if theirs := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, other.AccessToken, 200)); len(theirs) != 0 {
		t.Fatalf("another account sees the keys: %+v", theirs)
	}
	f.call("GET", "/v1/agent/spaces", nil, k.Secret, 200)
	if used := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, owner.AccessToken, 200)); used[1].LastUsedAt == nil {
		t.Fatalf("last_used_at not set: %+v", used[1])
	}
	f.call("DELETE", "/v1/keys/"+k.ID, nil, other.AccessToken, 404)
	f.call("DELETE", "/v1/keys/"+k.ID, nil, owner.AccessToken, 204)
	f.call("GET", "/v1/agent/spaces", nil, k.Secret, 401)
	f.call("DELETE", "/v1/keys/"+k.ID, nil, owner.AccessToken, 404)
	if list := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, owner.AccessToken, 200)); len(list) != 1 || list[0].ID != second.ID {
		t.Fatalf("after revoking: %+v", list)
	}
}

// A key is not a session, and a session is not a key.
//
//   - A key on the routes of a session (/v1/sync, /v1/spaces, /v1/keys, /v1/users/me): 401.
//   - A session's token on /v1/agent/...: 401. A key whose secret is changed by one character: 401.
func TestKeyIsNotASession(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	k := f.key(owner.AccessToken, grant(space, "note:read"))
	f.call("POST", "/v1/sync", roundWire{}, k.Secret, 401)
	f.call("GET", "/v1/spaces", nil, k.Secret, 401)
	f.call("GET", "/v1/keys", nil, k.Secret, 401)
	f.call("GET", "/v1/users/me", nil, k.Secret, 401)
	f.call("GET", "/v1/agent/spaces", nil, owner.AccessToken, 401)
	f.call("GET", "/v1/agent/spaces/"+space+"/notes", nil, owner.AccessToken, 401)
	at := len(k.Secret) - 5
	other := map[bool]string{true: "B", false: "A"}[k.Secret[at] == 'A']
	f.call("GET", "/v1/agent/spaces", nil, k.Secret[:at]+other+k.Secret[at+1:], 401)
}

// What a key can't be made with, and who can change it.
//
//   - A name that is empty or has a line break: 400 with field "name". Grants with an action its kind does not
//     know, or a change without read: 400 "actions"; a space twice: 400 "grants"; a space ID that is not a UUID:
//     400 "grants". An expiry in the past: 400 "expires_at".
//   - A space the account is not a member of: 404, and no key is made.
//   - Past Limits.AccountKeys keys: 409 too_many_keys.
func TestKeyRefusals(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.AccountKeys = 2 })
	_, owner := f.account("owner")
	_, other := f.account("other")
	space := f.space(owner.AccessToken, "Home").ID
	theirs := f.space(other.AccessToken, "Theirs").ID
	body := func(name string, grants []grantJSON, extra map[string]any) map[string]any {
		b := map[string]any{"name": name, "password": testPassword, "grants": grants}
		for k, v := range extra {
			b[k] = v
		}
		return b
	}
	ok := []grantJSON{grant(space, "task:read")}
	f.denied("POST", "/v1/keys", body("", ok, nil), owner.AccessToken, 400, "invalid_input", "name")
	f.denied("POST", "/v1/keys", body("a\nb", ok, nil), owner.AccessToken, 400, "invalid_input", "name")
	f.denied("POST", "/v1/keys", body("k", []grantJSON{grant(space, "note:read,complete")}, nil), owner.AccessToken, 400, "invalid_input", "actions")
	f.denied("POST", "/v1/keys", body("k", []grantJSON{grant(space, "task:complete")}, nil), owner.AccessToken, 400, "invalid_input", "actions")
	f.denied("POST", "/v1/keys", body("k", []grantJSON{grant(space, "task:read"), grant(space, "note:read")}, nil), owner.AccessToken, 400, "invalid_input", "grants")
	f.denied("POST", "/v1/keys", body("k", []grantJSON{grant("not-a-space", "task:read")}, nil), owner.AccessToken, 400, "invalid_input", "grants")
	f.denied("POST", "/v1/keys", body("k", ok, map[string]any{"expires_at": past(time.Hour)}), owner.AccessToken, 400, "invalid_input", "expires_at")
	f.call("POST", "/v1/keys", body("k", []grantJSON{grant(theirs, "task:read")}, nil), owner.AccessToken, 404)
	if list := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, owner.AccessToken, 200)); len(list) != 0 {
		t.Fatalf("a refused key was kept: %+v", list)
	}
	f.key(owner.AccessToken, ok...)
	f.key(owner.AccessToken)
	f.denied("POST", "/v1/keys", body("third", ok, nil), owner.AccessToken, 409, "too_many_keys", "")
}

// Who can change a key, and how.
//
//   - PATCH with a name only renames, without the password; with grants it needs the password (401 without), and
//     replaces them all. A key of another account, or one that does not exist: 404.
func TestKeyChanges(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, other := f.account("other")
	space := f.space(owner.AccessToken, "Home").ID
	k := f.key(owner.AccessToken, grant(space, "task:read"))
	renamed := parse[keyJSON](t, f.call("PATCH", "/v1/keys/"+k.ID, map[string]any{"name": "Renamed"}, owner.AccessToken, 200))
	if renamed.Name != "Renamed" || len(renamed.Grants) != 1 {
		t.Fatalf("renamed: %+v", renamed)
	}
	f.denied("PATCH", "/v1/keys/"+k.ID, map[string]any{"grants": []grantJSON{grant(space, "note:read")}}, owner.AccessToken, 401, "invalid_credentials", "")
	changed := parse[keyJSON](t, f.call("PATCH", "/v1/keys/"+k.ID, map[string]any{"grants": []grantJSON{grant(space, "note:read,edit")}, "password": testPassword}, owner.AccessToken, 200))
	if len(changed.Grants) != 1 || changed.Grants[0].Actions["task"] != nil || strings.Join(changed.Grants[0].Actions["note"], ",") != "read,edit" {
		t.Fatalf("grants not replaced: %+v", changed.Grants)
	}
	f.call("PATCH", "/v1/keys/"+k.ID, map[string]any{"name": "Mine"}, other.AccessToken, 404)
	f.call("PATCH", "/v1/keys/"+newUUID(), map[string]any{"name": "Mine"}, owner.AccessToken, 404)
}

// A key reaches only the spaces it was granted, and in each only what it was granted.
//
// The owner has two spaces, A and B; the key may read and create notes in A.
//   - GET /v1/agent/spaces lists A only, with role, membership_id, members and actions.
//   - The notes of A: 200. The notes of B, a note of B by its ID, a space that does not exist: 404, the same answer.
//   - The tasks of A: 403. Creating a task in A: 403. Creating a note in B: 404.
//   - A key that may only create notes makes them, and gets what it made back, but reads none: the list is 403,
//     the note by its ID 404.
func TestKeyReachesOnlyItsGrants(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	a, b := f.space(owner.AccessToken, "A").ID, f.space(owner.AccessToken, "B").ID
	inB := aNote(b, "Private", "not for the key")
	f.round(owner.AccessToken, roundWire{Notes: []noteWire{inB}})
	k := f.key(owner.AccessToken, grant(a, "note:read,create"))

	spaces := parse[map[string][]agentSpaceJSON](t, f.call("GET", "/v1/agent/spaces", nil, k.Secret, 200))["spaces"]
	if len(spaces) != 1 || spaces[0].ID != a || spaces[0].Role != "owner" || spaces[0].MembershipID != f.membershipOf(owner.AccessToken, a) ||
		len(spaces[0].Members) != 1 || strings.Join(spaces[0].Actions["note"], ",") != "read,create" || spaces[0].Actions["task"] != nil {
		t.Fatalf("spaces: %+v", spaces)
	}
	f.call("GET", "/v1/agent/spaces/"+a+"/notes", nil, k.Secret, 200)
	f.denied("GET", "/v1/agent/spaces/"+b+"/notes", nil, k.Secret, 404, "not_found", "")
	f.denied("GET", "/v1/agent/notes/"+inB.ID, nil, k.Secret, 404, "not_found", "")
	f.denied("GET", "/v1/agent/spaces/"+newUUID()+"/notes", nil, k.Secret, 404, "not_found", "")
	f.denied("GET", "/v1/agent/spaces/"+a+"/tasks", nil, k.Secret, 403, "forbidden", "")
	f.denied("POST", "/v1/agent/spaces/"+a+"/tasks", map[string]any{"title": "No"}, k.Secret, 403, "forbidden", "")
	f.denied("POST", "/v1/agent/spaces/"+b+"/notes", map[string]any{"title": "No"}, k.Secret, 404, "not_found", "")

	inbox := f.key(owner.AccessToken, grant(a, "note:create"))
	made := parse[agentNoteJSON](t, f.call("POST", "/v1/agent/spaces/"+a+"/notes", map[string]any{"title": "Idea", "body": "write it down"}, inbox.Secret, 201))
	if made.Title != "Idea" || made.Body == nil || *made.Body != "write it down" {
		t.Fatalf("made: %+v", made)
	}
	f.denied("GET", "/v1/agent/spaces/"+a+"/notes", nil, inbox.Secret, 403, "forbidden", "")
	f.denied("GET", "/v1/agent/notes/"+made.ID, nil, inbox.Secret, 404, "not_found", "")
}

// Each field of a change needs its action, and a change that needs one the key lacks changes nothing.
//
// A task and a note in a space; keys each granted read and one action.
//   - Tasks: done needs complete; due, time, deadline and deadline_time need reschedule; title and the others need
//     edit; delete needs delete. A key without it: 403, and the task is as it was.
//   - Notes: title and body need edit; pinned, archived, tags and project_id need organize.
//   - A change of done and due together needs both.
func TestKeyActionsAreChecked(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	task, note := aTask(space, "Water the plants"), aNote(space, "Plants", "basil")
	f.round(owner.AccessToken, roundWire{Notes: []noteWire{note}, Tasks: []taskWire{task}})
	keys := map[string]string{}
	for _, a := range []string{"task:read,edit", "task:read,complete", "task:read,reschedule", "task:read,delete", "note:read,edit", "note:read,organize"} {
		keys[a] = f.key(owner.AccessToken, grant(space, a)).Secret
	}
	taskPath, notePath := "/v1/agent/tasks/"+task.ID, "/v1/agent/notes/"+note.ID
	for _, c := range []struct {
		path   string
		change map[string]any
		allows string
	}{
		{taskPath, map[string]any{"done": true}, "task:read,complete"},
		{taskPath, map[string]any{"due": "2026-12-01", "time": "09:30"}, "task:read,reschedule"},
		{taskPath, map[string]any{"deadline": "2026-12-02"}, "task:read,reschedule"},
		{taskPath, map[string]any{"title": "Water the basil", "prio": 1}, "task:read,edit"},
		{notePath, map[string]any{"body": "basil and mint"}, "note:read,edit"},
		{notePath, map[string]any{"pinned": true, "tags": []string{"garden"}}, "note:read,organize"},
	} {
		for grantOf, secret := range keys {
			if grantOf[:4] != c.path[10:14] {
				continue
			}
			status := 403
			if grantOf == c.allows {
				status = 200
			}
			before := f.call("GET", c.path, nil, keys[c.allows], 200)
			f.call("PATCH", c.path, c.change, secret, status)
			if status == 403 && string(f.call("GET", c.path, nil, keys[c.allows], 200)) != string(before) {
				t.Fatalf("%v refused to %s changed the record", c.change, grantOf)
			}
		}
	}
	f.call("PATCH", taskPath, map[string]any{"done": false, "due": "2026-12-03"}, keys["task:read,complete"], 403)
	f.call("DELETE", taskPath, nil, keys["task:read,edit"], 403)
	f.call("DELETE", taskPath, nil, keys["task:read,delete"], 204)
	f.call("GET", taskPath, nil, keys["task:read,delete"], 404)
}

// What a key writes reaches the phones of the account and the other members, as a change of the account.
//
// A space of the owner with a member. The owner's key may create and complete tasks and create notes.
//   - The key creates a note and a task, then completes the task. The member's pull, and the owner's, receive the
//     note with its text and the task done, with updated_by the owner's membership.
//   - The task's data is the one of DATA.md: title, done true, prio 4, the other fields with their defaults.
//   - Both accounts' heads moved: their devices are told.
func TestKeyWritesReachThePhones(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna")
	owner, anna := tokens[0], tokens[1]
	k := f.key(owner, grant(space, "note:create", "task:read,create,complete"))
	start := f.pull(anna, 0).Next
	note := parse[agentNoteJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/notes", map[string]any{"title": "Shopping", "body": "- milk\r\n- bread", "type": "list", "tags": []string{"home"}}, k.Secret, 201))
	task := parse[agentTaskJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Buy milk", "note_id": note.ID}, k.Secret, 201))
	done := parse[agentTaskJSON](t, f.call("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"done": true}, k.Secret, 200))
	mine := f.membershipOf(owner, space)
	if !done.Done || done.Revision <= task.Revision || done.UpdatedBy == nil || *done.UpdatedBy != mine || done.NoteID == nil || *done.NoteID != note.ID {
		t.Fatalf("done: %+v", done)
	}
	for _, token := range []string{anna, owner} {
		got := f.pull(token, start)
		if len(got.Notes) != 1 || got.Notes[0].ID != note.ID || got.Notes[0].Text == nil || got.Notes[0].Text.Body != "- milk\n- bread" || got.Notes[0].UpdatedBy == nil || *got.Notes[0].UpdatedBy != mine {
			t.Fatalf("note received: %+v", got.Notes)
		}
		if !sameJSON(got.Notes[0].Data, object(map[string]any{"schema": 1, "type": "list", "pinned": false, "archived": false, "tags": []string{"home"}, "created_at": jsonField(t, got.Notes[0].Data, "created_at")})) {
			t.Fatalf("note data: %s", got.Notes[0].Data)
		}
		if len(got.Tasks) != 1 || got.Tasks[0].ID != task.ID || got.Tasks[0].UpdatedBy == nil || *got.Tasks[0].UpdatedBy != mine || got.Tasks[0].Note == nil || *got.Tasks[0].Note != note.ID {
			t.Fatalf("task received: %+v", got.Tasks)
		}
		var data map[string]any
		if err := json.Unmarshal(got.Tasks[0].Data, &data); err != nil || data["title"] != "Buy milk" || data["done"] != true || data["prio"] != float64(4) || data["schema"] != float64(1) || data["due"] != nil {
			t.Fatalf("task data: %s", got.Tasks[0].Data)
		}
		if got.Revision < done.Revision {
			t.Fatalf("the head did not move: %d < %d", got.Revision, done.Revision)
		}
	}
}

func jsonField(t *testing.T, data json.RawMessage, field string) any {
	t.Helper()
	var m map[string]any
	if err := json.Unmarshal(data, &m); err != nil {
		t.Fatal(err)
	}
	return m[field]
}

// A key changes only the fields it names: what the app wrote and the server does not know stays.
//
// A phone writes a task with fields of a newer app and a time; the key reschedules it and changes its title.
//   - The data the phone receives has the new due, the time as the app writes it ("5:00 PM"), the new title, and
//     every other field as the phone wrote it.
//   - The key reads the time back as HH:MM.
//   - A change made from an old revision is 409 conflict, and changes nothing; from the current one it is taken.
func TestKeyChangesOnlyWhatItNames(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	task := aTask(space, "Dentist")
	task.Data = object(map[string]any{"schema": 1, "title": "Dentist", "due": "2026-11-20", "time": "9:00 AM", "prio": 2, "reminders": []string{"before 30"}, "newer": map[string]any{"x": 1}})
	sent := f.round(owner.AccessToken, roundWire{Tasks: []taskWire{task}}).Outcomes[0].Task
	k := f.key(owner.AccessToken, grant(space, "task:read,edit,reschedule"))
	f.denied("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"due": "2026-11-21", "revision": sent.Revision + 1}, k.Secret, 409, "conflict", "")
	changed := parse[agentTaskJSON](t, f.call("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"due": "2026-11-21", "time": "17:00", "title": "Dentist (moved)", "revision": sent.Revision}, k.Secret, 200))
	if changed.Time != "17:00" || changed.Due == nil || *changed.Due != "2026-11-21" || changed.Prio != 2 {
		t.Fatalf("changed: %+v", changed)
	}
	got := f.pull(owner.AccessToken, sent.Revision)
	if len(got.Tasks) != 1 {
		t.Fatalf("not received: %+v", got.Tasks)
	}
	want := object(map[string]any{"schema": 1, "title": "Dentist (moved)", "due": "2026-11-21", "time": "5:00 PM", "prio": 2, "reminders": []string{"before 30"}, "newer": map[string]any{"x": 1}})
	if !sameJSON(got.Tasks[0].Data, want) {
		t.Fatalf("data %s, want %s", got.Tasks[0].Data, want)
	}
	f.denied("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"time": "5pm"}, k.Secret, 400, "invalid_input", "time")
	f.denied("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"prio": 7}, k.Secret, 400, "invalid_input", "prio")
	f.denied("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"title": nil}, k.Secret, 400, "invalid_input", "title")
	f.call("PATCH", "/v1/agent/tasks/"+task.ID, map[string]any{"colour": "red"}, k.Secret, 400)
}

// Completing a recurring task completes its occurrence: it comes back on its next date, as in the app.
//
// A daily task due on the key's today, with a habit, a relative and an absolute reminder, and a subtask without a
// recurrence due the same day.
//   - PATCH done true with today: the task is to do, due the next day, its habit counted, only "before 30" left.
//   - Its subtask is to do again, due the next day too.
//   - A phone receives both. A task without a recurrence is simply done.
//   - A today more than a day away from the server's is 400 "today".
func TestKeyCompletesARecurringTask(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	today := time.Now().UTC().Format(time.DateOnly)
	tomorrow := time.Now().UTC().AddDate(0, 0, 1).Format(time.DateOnly)
	habit, child := aTask(space, "Run"), aTask(space, "Stretch")
	habit.Data = object(map[string]any{"schema": 1, "title": "Run", "due": today, "reminders": []string{"before 30", "at " + today + "T07:00"},
		"recurrence": map[string]any{"unit": "Day", "interval": 1, "fromCompletion": false, "anchorDay": nil}, "habit": map[string]any{"total": 4, "streak": 2, "best": 3}})
	child.Parent, child.Data = ref(habit.ID), object(map[string]any{"schema": 1, "title": "Stretch", "due": today, "done": true})
	sent := f.round(owner.AccessToken, roundWire{Tasks: []taskWire{habit, child}})
	k := f.key(owner.AccessToken, grant(space, "task:read,complete"))
	f.denied("PATCH", "/v1/agent/tasks/"+habit.ID, map[string]any{"done": true, "today": "2000-01-01"}, k.Secret, 400, "invalid_input", "today")
	done := parse[agentTaskJSON](t, f.call("PATCH", "/v1/agent/tasks/"+habit.ID, map[string]any{"done": true, "today": today}, k.Secret, 200))
	if done.Done || done.Due == nil || *done.Due != tomorrow || done.Recurrence == nil || done.Habit == nil || (*done.Habit)["total"] != 5 {
		t.Fatalf("completed occurrence: %+v", done)
	}
	sub := parse[agentTaskJSON](t, f.call("GET", "/v1/agent/tasks/"+child.ID, nil, k.Secret, 200))
	if sub.Done || sub.Due == nil || *sub.Due != tomorrow {
		t.Fatalf("subtask: %+v", sub)
	}
	got := f.pull(owner.AccessToken, sent.Revision)
	if len(got.Tasks) != 2 {
		t.Fatalf("the phone did not receive both: %+v", got.Tasks)
	}
	for _, tk := range got.Tasks {
		if tk.ID == habit.ID && (jsonField(t, tk.Data, "reminders").([]any)[0] != "before 30" || len(jsonField(t, tk.Data, "reminders").([]any)) != 1) {
			t.Fatalf("reminders: %s", tk.Data)
		}
	}
	plain := parse[agentTaskJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Once"}, f.key(owner.AccessToken, grant(space, "task:read,create")).Secret, 201))
	if once := parse[agentTaskJSON](t, f.call("PATCH", "/v1/agent/tasks/"+plain.ID, map[string]any{"done": true}, k.Secret, 200)); !once.Done || once.Due != nil {
		t.Fatalf("plain task: %+v", once)
	}
}

// A text a key replaces is kept as a version, even right after the account wrote it.
//
// The owner's phone writes a note; within the 10 minutes in which its own devices keep no version, the owner's key
// rewrites the body.
//   - The note has the key's text; GET /v1/notes/{note}/versions lists the phone's, reason overwritten.
func TestKeyKeepsTheTextItReplaces(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	note := aNote(space, "Draft", "written on the phone")
	f.round(owner.AccessToken, roundWire{Notes: []noteWire{note}})
	k := f.key(owner.AccessToken, grant(space, "note:read,edit"))
	changed := parse[agentNoteJSON](t, f.call("PATCH", "/v1/agent/notes/"+note.ID, map[string]any{"body": "rewritten by the key"}, k.Secret, 200))
	if changed.Body == nil || *changed.Body != "rewritten by the key" || changed.Title != "Draft" {
		t.Fatalf("changed: %+v", changed)
	}
	versions := parse[[]versionJSON](t, f.call("GET", "/v1/notes/"+note.ID+"/versions", nil, owner.AccessToken, 200))
	if len(versions) != 1 || versions[0].Reason != "overwritten" || versions[0].Title != "Draft" {
		t.Fatalf("versions: %+v", versions)
	}
	body := parse[versionJSON](t, f.call("GET", "/v1/notes/"+note.ID+"/versions/"+versions[0].ID, nil, owner.AccessToken, 200))
	if body.Body == nil || *body.Body != "written on the phone" {
		t.Fatalf("version body: %v", body.Body)
	}
}

// A grant goes with the membership it hangs on.
//
// A member makes a key for the shared space, then leaves it, and is invited again.
//   - After leaving: the space is not in /v1/agent/spaces, its notes are 404, GET /v1/keys shows no grant.
//   - After joining again: still nothing; the grant does not come back.
func TestKeyGrantGoesWithTheMembership(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna")
	owner, anna := tokens[0], tokens[1]
	k := f.key(anna, grant(space, "note:read"))
	f.call("GET", "/v1/agent/spaces/"+space+"/notes", nil, k.Secret, 200)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(anna, space), nil, anna, 204)
	check := func(when string) {
		if spaces := parse[map[string][]agentSpaceJSON](t, f.call("GET", "/v1/agent/spaces", nil, k.Secret, 200))["spaces"]; len(spaces) != 0 {
			t.Fatalf("%s: the key still reaches %+v", when, spaces)
		}
		f.call("GET", "/v1/agent/spaces/"+space+"/notes", nil, k.Secret, 404)
		if list := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, anna, 200)); len(list) != 1 || len(list[0].Grants) != 0 {
			t.Fatalf("%s: %+v", when, list)
		}
	}
	check("after leaving")
	f.join(anna, f.invite(owner, space), "")
	check("after joining again")
}

// An expired key is refused, and listed as expired.
func TestKeyExpires(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	k := parse[keyJSON](t, f.call("POST", "/v1/keys", map[string]any{"name": "Short", "password": testPassword, "expires_at": time.Now().Add(time.Hour).UTC(), "grants": []grantJSON{grant(space, "note:read")}}, owner.AccessToken, 201))
	if k.ExpiresAt == nil || k.Expired {
		t.Fatalf("created: %+v", k)
	}
	f.call("GET", "/v1/agent/spaces", nil, k.Secret, 200)
	if _, err := f.store.DB.Exec(`UPDATE api_keys SET expires_at=now()-interval '1 second' WHERE id=$1`, k.ID); err != nil {
		t.Fatal(err)
	}
	f.call("GET", "/v1/agent/spaces", nil, k.Secret, 401)
	if list := parse[[]keyJSON](t, f.call("GET", "/v1/keys", nil, owner.AccessToken, 200)); len(list) != 1 || !list[0].Expired {
		t.Fatalf("listed: %+v", list)
	}
}

// Links a key sets stay in the record's space and keep two levels of tasks.
//
//   - A project or note of another space, or one that does not exist: 400 with the field. A template made pinned,
//     or a type that is not one: 400 with the field.
//   - A parent that has a parent, the task itself, or a parent for a task that has subtasks: 400 "parent_id".
//   - A project of the space is taken; deleting it leaves the note in the space without it.
func TestKeyLinksStayInTheirSpace(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space, other := f.space(owner.AccessToken, "Home").ID, f.space(owner.AccessToken, "Work").ID
	k := f.key(owner.AccessToken, grant(space, "project:read,create,rename,delete", "note:read,create,organize", "task:read,create,edit"))
	elsewhere := projectWire{ID: newUUID(), Space: other, Name: "Elsewhere", At: past(time.Minute)}
	f.round(owner.AccessToken, roundWire{Projects: []projectWire{elsewhere}})
	f.denied("POST", "/v1/agent/spaces/"+space+"/notes", map[string]any{"title": "x", "project_id": elsewhere.ID}, k.Secret, 400, "invalid_input", "project_id")
	f.denied("POST", "/v1/agent/spaces/"+space+"/notes", map[string]any{"title": "x", "type": "template", "pinned": true}, k.Secret, 400, "invalid_input", "pinned")
	f.denied("POST", "/v1/agent/spaces/"+space+"/notes", map[string]any{"title": "x", "type": "poster"}, k.Secret, 400, "invalid_input", "type")
	f.denied("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "x", "note_id": newUUID()}, k.Secret, 400, "invalid_input", "note_id")
	project := parse[agentProjectJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/projects", map[string]any{"name": "Garden"}, k.Secret, 201))
	f.denied("POST", "/v1/agent/spaces/"+space+"/projects", map[string]any{"name": " garden "}, k.Secret, 409, "name_taken", "")
	note := parse[agentNoteJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/notes", map[string]any{"title": "Seeds", "project_id": project.ID}, k.Secret, 201))
	if note.ProjectID == nil || *note.ProjectID != project.ID {
		t.Fatalf("note: %+v", note)
	}
	parent := parse[agentTaskJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Parent"}, k.Secret, 201))
	child := parse[agentTaskJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Child", "parent_id": parent.ID}, k.Secret, 201))
	if child.ParentID == nil || *child.ParentID != parent.ID {
		t.Fatalf("child: %+v", child)
	}
	f.denied("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Grandchild", "parent_id": child.ID}, k.Secret, 400, "invalid_input", "parent_id")
	f.denied("PATCH", "/v1/agent/tasks/"+parent.ID, map[string]any{"parent_id": parent.ID}, k.Secret, 400, "invalid_input", "parent_id")
	loner := parse[agentTaskJSON](t, f.call("POST", "/v1/agent/spaces/"+space+"/tasks", map[string]any{"title": "Loner"}, k.Secret, 201))
	f.denied("PATCH", "/v1/agent/tasks/"+parent.ID, map[string]any{"parent_id": loner.ID}, k.Secret, 400, "invalid_input", "parent_id")
	renamed := parse[agentProjectJSON](t, f.call("PATCH", "/v1/agent/projects/"+project.ID, map[string]any{"name": "Vegetable garden"}, k.Secret, 200))
	if renamed.Name != "Vegetable garden" || renamed.Revision <= project.Revision {
		t.Fatalf("renamed: %+v", renamed)
	}
	f.call("DELETE", "/v1/agent/projects/"+project.ID, nil, k.Secret, 204)
	if left := parse[agentNoteJSON](t, f.call("GET", "/v1/agent/notes/"+note.ID, nil, k.Secret, 200)); left.ProjectID != nil {
		t.Fatalf("the note kept a deleted project: %+v", left)
	}
	if list := parse[map[string][]agentProjectJSON](t, f.call("GET", "/v1/agent/spaces/"+space+"/projects", nil, k.Secret, 200))["projects"]; len(list) != 0 {
		t.Fatalf("projects: %+v", list)
	}
}

// A key's listings filter and come in pages.
//
// Notes: three, one archived, one of type list, one that says "basil". Tasks: three, one done, two with due days.
//   - q finds in title and body, whatever the case; archived, type, done, due_from and due_to filter.
//   - limit cuts the page and says more; offset goes on. Tasks come by due day, those without one last.
//   - A parameter that is unknown, given twice, or not valid: 400 with its name as the field.
//   - A list carries no body; one note read by its ID does.
func TestKeyListsFilterAndPage(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	basil, list, archived := aNote(space, "Garden", "Basil and mint"), aNote(space, "Shopping", "- milk"), aNote(space, "Old", "gone")
	list.Data = object(map[string]any{"type": "list"})
	archived.Data = object(map[string]any{"archived": true})
	late, soon, open := aTask(space, "Late"), aTask(space, "Soon"), aTask(space, "Someday")
	late.Data = object(map[string]any{"title": "Late", "due": "2026-12-20"})
	soon.Data = object(map[string]any{"title": "Soon", "due": "2026-12-01", "done": true})
	f.round(owner.AccessToken, roundWire{Notes: []noteWire{basil, list, archived}, Tasks: []taskWire{late, soon, open}})
	k := f.key(owner.AccessToken, grant(space, "note:read", "task:read"))
	notes := func(query string) ([]agentNoteJSON, bool) {
		t.Helper()
		page := parse[struct {
			Notes []agentNoteJSON `json:"notes"`
			More  bool            `json:"more"`
		}](t, f.call("GET", "/v1/agent/spaces/"+space+"/notes?"+query, nil, k.Secret, 200))
		return page.Notes, page.More
	}
	if got, _ := notes("q=" + url.QueryEscape("BASIL")); len(got) != 1 || got[0].ID != basil.ID || got[0].Body != nil {
		t.Fatalf("q: %+v", got)
	}
	if got, _ := notes("archived=false"); len(got) != 2 {
		t.Fatalf("archived=false: %+v", got)
	}
	if got, _ := notes("type=list"); len(got) != 1 || got[0].ID != list.ID || got[0].Type != "list" {
		t.Fatalf("type: %+v", got)
	}
	first, more := notes("limit=2")
	second, last := notes("limit=2&offset=2")
	if len(first) != 2 || !more || len(second) != 1 || last {
		t.Fatalf("pages: %d %v, %d %v", len(first), more, len(second), last)
	}
	tasks := func(query string) []agentTaskJSON {
		t.Helper()
		return parse[struct {
			Tasks []agentTaskJSON `json:"tasks"`
		}](t, f.call("GET", "/v1/agent/spaces/"+space+"/tasks?"+query, nil, k.Secret, 200)).Tasks
	}
	if got := tasks(""); len(got) != 3 || got[0].ID != soon.ID || got[1].ID != late.ID || got[2].ID != open.ID {
		t.Fatalf("order: %+v", got)
	}
	if got := tasks("done=false&due_from=2026-12-02&due_to=2026-12-31"); len(got) != 1 || got[0].ID != late.ID {
		t.Fatalf("filters: %+v", got)
	}
	for query, field := range map[string]string{"sort=due": "sort", "done=yes": "done", "due_from=tomorrow": "due_from", "limit=0": "limit", "q=a&q=b": "q", "project_id=x": "project_id"} {
		f.denied("GET", "/v1/agent/spaces/"+space+"/tasks?"+query, nil, k.Secret, 400, "invalid_input", field)
	}
}
