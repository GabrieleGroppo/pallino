package httpapi_test

import (
	"encoding/json"
	"io"
	"log/slog"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
)

// The contract of shared spaces, notes and tasks as a client reads it, and what the tests of the skeleton
// (round_test.go, sharing_test.go, notes_test.go, versions_test.go, tasks_test.go, blobs_test.go) are written
// with. Like wire_test.go, these are the tests' own types: never the server's DTOs.

// phase skips a test of the skeleton until its phase of docs/IMPLEMENTING.md is written. Who writes a phase
// deletes this line from its tests, one by one, and writes each body from the comment above it.
func phase(t *testing.T, n int) {
	t.Helper()
	t.Skipf("phase %d of docs/IMPLEMENTING.md is not implemented", n)
}

// publicURL is the origin the test servers make invitation links with.
const publicURL = "https://pallino.test"

// newFixtureWith starts a server with other options than the defaults: lower limits, to reach them with a few
// records, or a place for the images.
func newFixtureWith(t *testing.T, change func(*httpapi.Options)) *fixture {
	t.Helper()
	store := testStore(t)
	options := httpapi.Options{PublicURL: publicURL, Limits: cloud.DefaultLimits}
	if change != nil {
		change(&options)
	}
	server := httptest.NewServer(httpapi.NewWithOptions(store, slog.New(slog.NewTextHandler(io.Discard, nil)), options))
	t.Cleanup(server.Close)
	return &fixture{t, store, server}
}

// ---- sharing

type memberJSON struct {
	ID       string    `json:"id"`
	UserID   string    `json:"user_id"`
	Username string    `json:"username"`
	Name     string    `json:"name"`
	Role     string    `json:"role"`
	JoinedAt time.Time `json:"joined_at"`
}

type invitationCreatedJSON struct {
	ID        string    `json:"id"`
	Link      string    `json:"link"`
	ExpiresAt time.Time `json:"expires_at"`
}

type invitationJSON struct {
	ID         string     `json:"id"`
	Status     string     `json:"status"`
	CreatedAt  time.Time  `json:"created_at"`
	ExpiresAt  time.Time  `json:"expires_at"`
	AcceptedBy *string    `json:"accepted_by"`
	AcceptedAt *time.Time `json:"accepted_at"`
}

type previewJSON struct {
	SpaceID   string `json:"space_id"`
	SpaceName string `json:"space_name"`
	Palette   int    `json:"palette"`
	Owner     struct {
		Username string `json:"username"`
		Name     string `json:"name"`
	} `json:"owner"`
	Members   int       `json:"members"`
	ExpiresAt time.Time `json:"expires_at"`
	Server    string    `json:"server"`
}

// sharedSpaceJSON is a space of the snapshot: spaceJSON with who owns it and who is in it.
type sharedSpaceJSON struct {
	spaceJSON
	Owner   string `json:"owner"`
	Members []struct {
		ID   string `json:"id"`
		Name string `json:"name"`
		Role string `json:"role"`
	} `json:"members"`
}

type goneSpaceJSON struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
	Reason    string    `json:"reason"`
}

type snapshotJSON struct {
	Spaces   []sharedSpaceJSON `json:"spaces"`
	Deleted  []goneSpaceJSON   `json:"deleted"`
	Rejected []string          `json:"rejected"`
}

// invite makes an invitation as the owner and returns its secret: what follows the # of the link.
func (f *fixture) invite(owner, space string) string {
	f.t.Helper()
	created := parse[invitationCreatedJSON](f.t, f.call("POST", "/v1/spaces/"+space+"/invitations", nil, owner, 201))
	prefix := publicURL + "/invite#"
	if !strings.HasPrefix(created.Link, prefix) {
		f.t.Fatalf("link %q does not start with %q", created.Link, prefix)
	}
	return strings.TrimPrefix(created.Link, prefix)
}

// join accepts an invitation and returns the space as the new member sees it.
func (f *fixture) join(token, secret, name string) sharedSpaceJSON {
	f.t.Helper()
	return parse[sharedSpaceJSON](f.t, f.call("POST", "/v1/invitations/accept", map[string]string{"token": secret, "name": name}, token, 200))
}

// shared makes one account per username and a space of the first that all the others have joined. It returns the
// space's ID and the access tokens, in the order of the usernames: the owner's first.
func (f *fixture) shared(usernames ...string) (space string, tokens []string) {
	f.t.Helper()
	for _, username := range usernames {
		_, t := f.account(username)
		tokens = append(tokens, t.AccessToken)
	}
	space = f.space(tokens[0], "Shared").ID
	for _, token := range tokens[1:] {
		f.join(token, f.invite(tokens[0], space), "")
	}
	return space, tokens
}

// membershipOf returns the caller's own membership ID in a space: what `updated_by` and a task's `who` carry.
func (f *fixture) membershipOf(token, space string) string {
	f.t.Helper()
	return parse[spaceJSON](f.t, f.call("GET", "/v1/spaces/"+space, nil, token, 200)).MembershipID
}

// ---- one round of POST /v1/sync

type blobRefWire struct {
	File  string `json:"file"`
	W     int    `json:"w"`
	H     int    `json:"h"`
	Bytes int64  `json:"bytes"`
}

// noteTextWire is a note's text, both ways: base_revision travels up, updated_by down.
type noteTextWire struct {
	Title     string        `json:"title"`
	Body      string        `json:"body"`
	UpdatedAt time.Time     `json:"updated_at"`
	Base      int64         `json:"base_revision,omitempty"`
	UpdatedBy *string       `json:"updated_by,omitempty"`
	Blobs     []blobRefWire `json:"blobs"`
}

// noteWire is a note, both ways: base_revision travels up; revision, updated_by and text_revision down.
type noteWire struct {
	ID           string          `json:"id"`
	Space        string          `json:"space_id"`
	Project      *string         `json:"project_id"`
	At           time.Time       `json:"updated_at"`
	Base         int64           `json:"base_revision,omitempty"`
	Data         json.RawMessage `json:"data"`
	Text         *noteTextWire   `json:"text,omitempty"`
	Revision     int64           `json:"revision,omitempty"`
	UpdatedBy    *string         `json:"updated_by,omitempty"`
	TextRevision int64           `json:"text_revision,omitempty"`
}

// taskWire is a task, both ways.
type taskWire struct {
	ID        string          `json:"id"`
	Space     string          `json:"space_id"`
	Project   *string         `json:"project_id"`
	Note      *string         `json:"note_id"`
	Parent    *string         `json:"parent_id"`
	At        time.Time       `json:"updated_at"`
	Base      int64           `json:"base_revision,omitempty"`
	Data      json.RawMessage `json:"data"`
	Revision  int64           `json:"revision,omitempty"`
	UpdatedBy *string         `json:"updated_by,omitempty"`
}

// goneWire is a deletion, both ways: base_revision travels up; space_id and revision down.
type goneWire struct {
	Kind     string    `json:"kind,omitempty"`
	ID       string    `json:"id"`
	Space    string    `json:"space_id,omitempty"`
	At       time.Time `json:"deleted_at"`
	Base     int64     `json:"base_revision,omitempty"`
	Revision int64     `json:"revision,omitempty"`
}

// roundWire is the body of POST /v1/sync.
type roundWire struct {
	Since         int64           `json:"since"`
	Epoch         string          `json:"epoch,omitempty"`
	Page          string          `json:"page,omitempty"`
	Spaces        []syncSpaceJSON `json:"spaces,omitempty"`
	DeletedSpaces []tombstoneJSON `json:"deleted_spaces,omitempty"`
	Projects      []projectWire   `json:"projects,omitempty"`
	Notes         []noteWire      `json:"notes,omitempty"`
	Tasks         []taskWire      `json:"tasks,omitempty"`
	Deleted       []goneWire      `json:"deleted,omitempty"`
}

type roundOutcomeWire struct {
	Kind         string       `json:"kind"`
	ID           string       `json:"id"`
	Code         string       `json:"code"`
	Reason       string       `json:"reason"`
	Project      *projectWire `json:"project"`
	Note         *noteWire    `json:"note"`
	Task         *taskWire    `json:"task"`
	Deleted      *goneWire    `json:"deleted"`
	SavedVersion string       `json:"saved_version"`
	MissingBlobs []string     `json:"missing_blobs"`
}

// answerWire is the answer of POST /v1/sync.
type answerWire struct {
	Epoch    string             `json:"epoch"`
	Revision int64              `json:"revision"`
	Until    int64              `json:"until"`
	Next     int64              `json:"next_since"`
	More     bool               `json:"more"`
	Page     string             `json:"page"`
	Spaces   snapshotJSON       `json:"spaces"`
	Projects []projectWire      `json:"projects"`
	Notes    []noteWire         `json:"notes"`
	Tasks    []taskWire         `json:"tasks"`
	Deleted  []goneWire         `json:"deleted"`
	Outcomes []roundOutcomeWire `json:"outcomes"`
}

// round is one POST /v1/sync that has to answer 200.
func (f *fixture) round(token string, body roundWire) answerWire {
	f.t.Helper()
	return parse[answerWire](f.t, f.call("POST", "/v1/sync", body, token, 200))
}

// pull runs a whole round from since, page after page, sending nothing, and returns everything it delivered in
// the order it arrived, with the cursor and the spaces of the last answer. It fails when a page does not obey the
// rules of a round: the cursor stays at since while there is more, until does not change, and the last page moves
// the cursor to until with no page left.
func (f *fixture) pull(token string, since int64) answerWire {
	f.t.Helper()
	var all answerWire
	page := ""
	for i := 0; ; i++ {
		a := f.round(token, roundWire{Since: since, Page: page})
		if i > 0 && a.Until != all.Until {
			f.t.Fatalf("until changed during the round: %d then %d", all.Until, a.Until)
		}
		all.Projects = append(all.Projects, a.Projects...)
		all.Notes = append(all.Notes, a.Notes...)
		all.Tasks = append(all.Tasks, a.Tasks...)
		all.Deleted = append(all.Deleted, a.Deleted...)
		all.Epoch, all.Revision, all.Until, all.Next, all.Spaces = a.Epoch, a.Revision, a.Until, a.Next, a.Spaces
		if !a.More {
			if a.Next != a.Until || a.Page != "" {
				f.t.Fatalf("round over with next_since=%d until=%d page=%q", a.Next, a.Until, a.Page)
			}
			return all
		}
		if a.Next != since || a.Page == "" {
			f.t.Fatalf("round going on with next_since=%d since=%d page=%q", a.Next, since, a.Page)
		}
		if i > 10000 {
			f.t.Fatal("the round does not end")
		}
		page = a.Page
	}
}

// ---- records to send

// ref is a link that is there; a link that is not is nil.
func ref(id string) *string { return &id }

// object is a JSON object for `data`.
func object(fields map[string]any) json.RawMessage {
	b, _ := json.Marshal(fields)
	return b
}

// aNote is a new note in a space, made a minute ago, with a text.
func aNote(space, title, body string) noteWire {
	at := past(time.Minute)
	return noteWire{
		ID: newUUID(), Space: space, At: at,
		Data: object(map[string]any{"schema": 1, "type": "note", "pinned": false, "archived": false, "tags": []string{}}),
		Text: &noteTextWire{Title: title, Body: body, UpdatedAt: at, Blobs: []blobRefWire{}},
	}
}

// aTask is a new task in a space, made a minute ago.
func aTask(space, title string) taskWire {
	return taskWire{ID: newUUID(), Space: space, At: past(time.Minute), Data: object(map[string]any{"schema": 1, "title": title, "done": false})}
}

// sameJSON reports whether two JSON values are the same whatever their key order and spacing: `data` comes back
// equal, not byte for byte.
func sameJSON(a, b json.RawMessage) bool {
	var x, y any
	if json.Unmarshal(a, &x) != nil || json.Unmarshal(b, &y) != nil {
		return false
	}
	p, _ := json.Marshal(x)
	q, _ := json.Marshal(y)
	return string(p) == string(q)
}
