package httpapi_test

import (
	"encoding/json"
	"fmt"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
)

// Phase 3: notes. Lists, bookmarks and templates are notes with another `type` in their data: the server does not
// tell them apart, and they need no tests of their own beyond TestNoteDataIsKeptAsItIs.
//
// "The header" is space, project and data, with updated_at and base_revision; "the text" is title and body, with
// its own updated_at and base_revision inside `text`. aNote(space, title, body) is a new note with both.

// A note goes up from one device and comes down to another.
//
// One account, device A sends aNote.
//   - The outcome is {kind "note", code "settled"} with the note: its revision, text_revision equal to revision,
//     updated_by the account's membership in the space, and NO text (the server's is the one just sent).
//   - Device B, from since 0, receives the note with its text: title, body, updated_at, updated_by, blobs [].
//   - Device A's next round, from the cursor of before its write, receives it too (a device applies its own echo
//     idempotently); from the cursor after, nothing.
func TestNoteGoesUpAndComesDown(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	b := f.device("owner")
	space := f.space(a.AccessToken, "Notes")
	before := f.round(a.AccessToken, roundWire{}).Next
	n := aNote(space.ID, "Tesi", "# Tesi\n\nCapitolo 1")
	r := f.round(a.AccessToken, roundWire{Since: before, Notes: []noteWire{n}})
	o := r.Outcomes[0]
	if o.Kind != "note" || o.Code != "settled" || o.Note == nil || o.Note.Revision == 0 || o.Note.TextRevision != o.Note.Revision ||
		o.Note.UpdatedBy == nil || *o.Note.UpdatedBy != space.MembershipID || o.Note.Text != nil {
		t.Fatalf("bad outcome: %+v %+v", o, o.Note)
	}
	down := f.pull(b, 0).Notes
	if len(down) != 1 || down[0].Text == nil {
		t.Fatalf("the other device received: %+v", down)
	}
	text := down[0].Text
	if text.Title != "Tesi" || text.Body != n.Text.Body || !text.UpdatedAt.Equal(n.Text.UpdatedAt) || text.UpdatedBy == nil || *text.UpdatedBy != space.MembershipID || text.Blobs == nil || len(text.Blobs) != 0 {
		t.Fatalf("bad text: %+v", text)
	}
	if echo := f.pull(a.AccessToken, before).Notes; len(echo) != 1 {
		t.Fatalf("the writing device's echo: %+v", echo)
	}
	if after := f.pull(a.AccessToken, r.Next).Notes; len(after) != 0 {
		t.Fatalf("from the cursor after the write: %+v", after)
	}
}

// The server keeps `data` without reading it.
//
// Four notes whose data has type "list", "bookmark", "template" and "note", each with fields the server has never
// heard of (nested objects, arrays, numbers, null), and no "schema" in one of them.
//   - All are "settled", and come back with data equal as JSON (sameJSON): no key added, dropped or changed.
//   - A list's body ("- [ ] milk") and a bookmark's body (link, description, image) come back byte for byte.
func TestNoteDataIsKeptAsItIs(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	cases := []struct {
		data map[string]any
		body string
	}{
		{map[string]any{"schema": 1, "type": "list", "pinned": true, "nested": map[string]any{"a": []any{1, 2.5, nil, "x"}}}, "- [ ] milk\n- [x] bread\n"},
		{map[string]any{"schema": 1, "type": "bookmark", "site": map[string]any{"url": "https://example.org", "image": nil}}, "[Example](https://example.org)\n\nA description.\n\n![](img/x.png)\r\n"},
		{map[string]any{"schema": 1, "type": "template", "future": []any{map[string]any{"deep": true}}, "n": 12345678901234}, "## Template\n"},
		{map[string]any{"type": "note", "tags": []string{"idee"}, "created_at": nil}, "plain"},
	}
	var sent []noteWire
	for _, c := range cases {
		n := aNote(space.ID, "Title", c.body)
		n.Data = object(c.data)
		sent = append(sent, n)
	}
	for _, o := range f.round(a.AccessToken, roundWire{Notes: sent}).Outcomes {
		if o.Code != "settled" {
			t.Fatalf("not settled: %+v", o)
		}
	}
	got := map[string]noteWire{}
	for _, n := range f.pull(a.AccessToken, 0).Notes {
		got[n.ID] = n
	}
	for _, n := range sent {
		back := got[n.ID]
		if !sameJSON(back.Data, n.Data) {
			t.Fatalf("data changed: sent %s, got %s", n.Data, back.Data)
		}
		if back.Text == nil || back.Text.Body != n.Text.Body {
			t.Fatalf("body changed: %+v", back.Text)
		}
	}
}

// Sending the same note again costs nothing.
//
// The same request twice.
//   - The second answer's outcome carries the same revision and text_revision; the account's head did not move;
//     the note has no versions.
//   - The same with only the header (no text) the second time.
func TestSendingANoteAgainChangesNothing(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "Title", "Body")
	first := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}})
	again := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}})
	header := n
	header.Text = nil
	headerOnly := f.round(a.AccessToken, roundWire{Notes: []noteWire{header}})
	want := first.Outcomes[0].Note
	for _, r := range []answerWire{again, headerOnly} {
		o := r.Outcomes[0].Note
		if r.Revision != first.Revision || o == nil || o.Revision != want.Revision || o.TextRevision != want.TextRevision {
			t.Fatalf("a repeated send changed something: head %d (was %d), %+v", r.Revision, first.Revision, o)
		}
	}
	if v := f.versions(a.AccessToken, n.ID); len(v) != 0 {
		t.Fatalf("a repeated send kept versions: %+v", v)
	}
}

// Header and text are decided apart.
//
// A note at revision r. Device A sends a new text from base r (accepted: revision r2, text_revision r2). Device B,
// which has not seen that, pins the note: header only, base r, a later updated_at.
//   - B's header is accepted (its base is stale, its time is later), and the text is A's: the outcome has no text
//     and no saved_version.
//   - A third device pulling from r2 receives the note WITHOUT text: the text did not change after r2.
//   - A header sent with an older updated_at and the stale base loses: the outcome carries the server's data.
func TestNoteHeaderAndTextAreDecidedApart(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "Title", "Body")
	n.At, n.Text.UpdatedAt = past(time.Hour), past(time.Hour)
	r := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note.Revision
	text := n
	text.Base, text.Text = r, &noteTextWire{Title: "Title", Body: "New body", UpdatedAt: past(30 * time.Minute), Base: r, Blobs: []blobRefWire{}}
	written := f.round(a.AccessToken, roundWire{Notes: []noteWire{text}}).Outcomes[0].Note
	r2 := written.Revision
	if written.TextRevision != r2 || r2 <= r {
		t.Fatalf("the text change: %+v", written)
	}
	pin := n
	pin.Base, pin.Text, pin.At = r, nil, past(10*time.Minute)
	pin.Data = object(map[string]any{"schema": 1, "type": "note", "pinned": true})
	o := f.round(a.AccessToken, roundWire{Notes: []noteWire{pin}}).Outcomes[0]
	if o.Code != "settled" || o.Note == nil || o.Note.Text != nil || o.SavedVersion != "" || !sameJSON(o.Note.Data, pin.Data) || o.Note.TextRevision != r2 {
		t.Fatalf("the pin from a stale base: %+v %+v", o, o.Note)
	}
	third := f.pull(f.device("owner"), r2).Notes
	if len(third) != 1 || third[0].Text != nil || third[0].TextRevision != r2 {
		t.Fatalf("a device at r2 received the text again: %+v", third)
	}
	older := pin
	older.At, older.Data = past(2*time.Hour), object(map[string]any{"schema": 1, "type": "note", "archived": true})
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{older}}).Outcomes[0]; o.Note == nil || !sameJSON(o.Note.Data, pin.Data) {
		t.Fatalf("an older header from a stale base won: %+v", o.Note)
	}
}

// The one conflict rule, on a note's header (the same table as for projects: TestContentSyncRevisionsOutcomesAndRestore).
//
//   - base = the note's revision, a time OLDER than the stored one: accepted (a causal edit beats the clocks).
//   - a stale base and a later time: accepted. A stale base and the same time, or an earlier one: the server's stays.
//   - a stale base and a time in the future: the server's stays.
//   - base = the note's revision and a time in the future: accepted, saved with the server's clock, not the future.
func TestNoteHeaderLatestChangeWins(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "Title", "Body")
	n.At = past(time.Hour)
	current := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	k := 0
	send := func(base int64, at time.Time) (*noteWire, bool) {
		t.Helper()
		k++
		h := n
		h.Text, h.Base, h.At = nil, base, at
		h.Data = object(map[string]any{"schema": 1, "type": "note", "k": k})
		got := f.round(a.AccessToken, roundWire{Notes: []noteWire{h}}).Outcomes[0].Note
		return got, sameJSON(got.Data, h.Data)
	}
	stale := current.Revision
	// causal, with a clock behind
	got, won := send(current.Revision, current.At.Add(-time.Hour))
	if !won {
		t.Fatal("a causal edit lost to the clocks")
	}
	current = got
	for _, c := range []struct {
		name string
		at   time.Time
		win  bool
	}{
		{"a stale base and the same time", current.At, false},
		{"a stale base and an earlier time", current.At.Add(-time.Second), false},
		{"a stale base and a time in the future", time.Now().Add(time.Hour), false},
		{"a stale base and a later time", current.At.Add(time.Second), true},
	} {
		got, won := send(stale, c.at)
		if won != c.win {
			t.Fatalf("%s: won %v", c.name, won)
		}
		if won {
			current = got
		}
	}
	got, won = send(current.Revision, time.Now().Add(24*time.Hour))
	if !won || got.At.After(time.Now().Add(time.Minute)) {
		t.Fatalf("a causal edit from the future: won %v, saved at %v", won, got.At)
	}
}

// A note's text travels only when it is new for who receives it.
//
// A note of 200 KB of body.
//   - After a change of header only, a device pulling from before that change receives the note without `text`
//     and with the text_revision it already has.
//   - After a change of text, it receives `text`.
//   - A device from since 0 always receives `text`.
func TestNoteTextTravelsOnlyWhenNew(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "Big", strings.Repeat("x", 200<<10))
	created := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}})
	note := created.Outcomes[0].Note
	header := n
	header.Text, header.Base, header.At = nil, note.Revision, past(time.Second)
	header.Data = object(map[string]any{"schema": 1, "type": "note", "pinned": true})
	pinned := f.round(a.AccessToken, roundWire{Since: created.Next, Notes: []noteWire{header}})
	if got := f.pull(a.AccessToken, created.Next).Notes; len(got) != 1 || got[0].Text != nil || got[0].TextRevision != note.TextRevision {
		t.Fatalf("a change of header sent the text: %+v", got)
	}
	text := n
	text.Base = pinned.Outcomes[0].Note.Revision
	text.Text = &noteTextWire{Title: "Big", Body: "small now", UpdatedAt: past(time.Second), Base: note.TextRevision, Blobs: []blobRefWire{}}
	f.round(a.AccessToken, roundWire{Since: pinned.Next, Notes: []noteWire{text}})
	if got := f.pull(a.AccessToken, pinned.Next).Notes; len(got) != 1 || got[0].Text == nil || got[0].Text.Body != "small now" {
		t.Fatalf("a change of text did not send it: %+v", got)
	}
	if got := f.pull(a.AccessToken, 0).Notes; len(got) != 1 || got[0].Text == nil {
		t.Fatalf("a device with nothing did not receive the text: %+v", got)
	}
}

// A note can't begin, or come back, without its text.
//
//   - A note the server never saw, sent without `text`: "text_required", no record, nothing saved.
//   - A note that was deleted, sent again from its tombstone's revision without `text`: "text_required".
//   - The same with `text`: "settled", the note is back, alive, with a new revision.
//   - A header-only write to a note that is alive is fine.
func TestNoteNeedsItsTextToExist(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	bare := aNote(space.ID, "Title", "Body")
	bare.Text = nil
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{bare}}).Outcomes[0]; o.Code != "text_required" || o.Note != nil {
		t.Fatalf("a note without text was born: %+v", o)
	}
	if got := f.pull(a.AccessToken, 0).Notes; len(got) != 0 {
		t.Fatalf("something was saved: %+v", got)
	}
	n := aNote(space.ID, "Title", "Body")
	rev := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note.Revision
	gone := f.round(a.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: n.ID, At: time.Now().UTC(), Base: rev}}}).Outcomes[0].Deleted
	back := n
	back.Base, back.Text = gone.Revision, nil
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{back}}).Outcomes[0]; o.Code != "text_required" || o.Note != nil {
		t.Fatalf("a deleted note came back without text: %+v", o)
	}
	back.Text = n.Text
	o := f.round(a.AccessToken, roundWire{Notes: []noteWire{back}}).Outcomes[0]
	if o.Code != "settled" || o.Note == nil || o.Note.Revision <= gone.Revision {
		t.Fatalf("a deleted note with its text did not come back: %+v", o)
	}
	header := n
	header.Text, header.Base, header.At = nil, o.Note.Revision, past(time.Second)
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{header}}).Outcomes[0]; o.Code != "settled" || o.Note == nil {
		t.Fatalf("a header to a note that is alive: %+v", o)
	}
}

// A note that is unusable on its own gets "invalid", and the others of the request go on.
//
// One request with a good note and, one at a time, a note with: a zero updated_at; a negative base_revision; data
// that is an array, a string, or missing; data longer than Limits.NoteDataBytes; data PostgreSQL can't keep (a
// string with \u0000); a text with a zero updated_at;
// a title of Limits.NoteTitleChars + 1 characters, or with a line break; title + body past Limits.NoteTextBytes;
// more blobs than Limits.NoteBlobs; a blob whose file is not "<64 hex>.<ext>"; the same blob twice.
//   - The bad one's outcome is "invalid" with reason "updated_at", "base_revision", "data", "data",
//     "text.updated_at", "title", "body", "blobs" … as cloud.NoteFault says, and no record; the good one is "settled".
//   - A title of exactly the limit, an empty title, an empty body: fine.
//   - These fail the WHOLE request with 400 invalid_input, and nothing is saved: an id or space_id or project_id
//     that is not a UUID; the same note ID twice; a note ID that is also in `deleted` with kind "note".
//   - Uppercase UUIDs are accepted and answered in lowercase.
func TestAnInvalidNoteDoesNotStopTheOthers(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	l := cloud.DefaultLimits
	blob := strings.Repeat("ab", 32) + ".webp"
	cases := []struct {
		reason string
		change func(*noteWire)
	}{
		{"updated_at", func(n *noteWire) { n.At = time.Time{} }},
		{"base_revision", func(n *noteWire) { n.Base = -1 }},
		{"data", func(n *noteWire) { n.Data = json.RawMessage(`[]`) }},
		{"data", func(n *noteWire) { n.Data = json.RawMessage(`"x"`) }},
		{"data", func(n *noteWire) { n.Data = nil }},
		{"data", func(n *noteWire) { n.Data = object(map[string]any{"x": strings.Repeat("a", l.NoteDataBytes)}) }},
		{"data", func(n *noteWire) { n.Data = json.RawMessage(`{"x":"\u0000"}`) }},
		{"data", func(n *noteWire) { n.Data = json.RawMessage(`{"x":"\ud800"}`) }},
		{"text.updated_at", func(n *noteWire) { n.Text.UpdatedAt = time.Time{} }},
		{"text.base_revision", func(n *noteWire) { n.Text.Base = -1 }},
		{"title", func(n *noteWire) { n.Text.Title = strings.Repeat("t", l.NoteTitleChars+1) }},
		{"title", func(n *noteWire) { n.Text.Title = "two\nlines" }},
		{"body", func(n *noteWire) { n.Text.Body = strings.Repeat("b", int(l.NoteTextBytes)) }},
		{"blobs", func(n *noteWire) {
			for i := 0; i <= l.NoteBlobs; i++ {
				n.Text.Blobs = append(n.Text.Blobs, blobRefWire{File: fmt.Sprintf("%064x.png", i)})
			}
		}},
		{"blobs", func(n *noteWire) { n.Text.Blobs = []blobRefWire{{File: "picture.png"}} }},
		{"blobs", func(n *noteWire) { n.Text.Blobs = []blobRefWire{{File: blob}, {File: blob}} }},
	}
	for _, c := range cases {
		good, bad := aNote(space.ID, "Good", "body"), aNote(space.ID, "Bad", "body")
		c.change(&bad)
		r := f.round(a.AccessToken, roundWire{Notes: []noteWire{bad, good}})
		if o := r.Outcomes[0]; o.Code != "invalid" || o.Reason != c.reason || o.Note != nil {
			t.Fatalf("want invalid %s: %+v", c.reason, o)
		}
		if o := r.Outcomes[1]; o.Code != "settled" || o.Note == nil {
			t.Fatalf("the good note beside an invalid %s: %+v", c.reason, o)
		}
	}
	for _, change := range []func(*noteWire){
		func(n *noteWire) { n.Text.Title = strings.Repeat("è", l.NoteTitleChars) },
		func(n *noteWire) { n.Text.Title = "" },
		func(n *noteWire) { n.Text.Body = "" },
	} {
		n := aNote(space.ID, "Fine", "body")
		change(&n)
		if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0]; o.Code != "settled" {
			t.Fatalf("a fine note: %+v", o)
		}
	}
	before := len(f.pull(a.AccessToken, 0).Notes)
	twice := aNote(space.ID, "Twice", "body")
	notUUID := "not-a-uuid"
	for _, body := range []roundWire{
		{Notes: []noteWire{func() noteWire { n := aNote(space.ID, "x", ""); n.ID = notUUID; return n }()}},
		{Notes: []noteWire{func() noteWire { n := aNote(space.ID, "x", ""); n.Space = notUUID; return n }()}},
		{Notes: []noteWire{func() noteWire { n := aNote(space.ID, "x", ""); n.Project = &notUUID; return n }()}},
		{Notes: []noteWire{twice, twice}},
		{Notes: []noteWire{twice}, Deleted: []goneWire{{Kind: "note", ID: strings.ToUpper(twice.ID), At: time.Now().UTC()}}},
	} {
		f.call("POST", "/v1/sync", body, a.AccessToken, 400)
	}
	if after := len(f.pull(a.AccessToken, 0).Notes); after != before {
		t.Fatalf("a refused request saved notes: %d then %d", before, after)
	}
	upper := aNote(strings.ToUpper(space.ID), "Upper", "body")
	upper.ID = strings.ToUpper(upper.ID)
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{upper}}).Outcomes[0]; o.Code != "settled" || o.ID != strings.ToLower(upper.ID) || o.Note.ID != o.ID || o.Note.Space != space.ID {
		t.Fatalf("uppercase UUIDs: %+v %+v", o, o.Note)
	}
}

// An ID that belongs to something the caller can't see is taken, and says nothing more.
//
// X has a note N in a space of its own. Y, who shares nothing with X, sends a note with N's ID into its own space.
//   - Y's outcome is "id_taken", with no note, no deleted, no reason. X's note is untouched, and X's head did not
//     move.
//   - Y deleting N: "id_taken". Y sending N again after X deleted it: still "id_taken" (the tombstone is X's).
//   - Y gives its note a new ID and sends it: "settled".
func TestNoteIDOfSomebodyElseIsTaken(t *testing.T) {
	f := newFixture(t)
	_, x := f.account("xavier")
	_, y := f.account("yvonne")
	sx, sy := f.space(x.AccessToken, "X"), f.space(y.AccessToken, "Y")
	n := aNote(sx.ID, "Private", "body")
	created := f.round(x.AccessToken, roundWire{Notes: []noteWire{n}})
	taken := func(r answerWire) {
		t.Helper()
		if o := r.Outcomes[0]; o.Code != "id_taken" || o.Note != nil || o.Deleted != nil || o.Reason != "" {
			t.Fatalf("want a bare id_taken: %+v", o)
		}
	}
	mine := n
	mine.Space, mine.Text = sy.ID, &noteTextWire{Title: "Mine", Body: "mine", UpdatedAt: time.Now().UTC(), Blobs: []blobRefWire{}}
	taken(f.round(y.AccessToken, roundWire{Notes: []noteWire{mine}}))
	if r := f.pull(x.AccessToken, 0); r.Revision != created.Revision || len(r.Notes) != 1 || r.Notes[0].Text.Title != "Private" {
		t.Fatalf("X's note or head changed: %+v", r)
	}
	taken(f.round(y.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: n.ID, At: time.Now().UTC()}}}))
	f.round(x.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: n.ID, At: time.Now().UTC(), Base: created.Outcomes[0].Note.Revision}}})
	taken(f.round(y.AccessToken, roundWire{Notes: []noteWire{mine}}))
	mine.ID = newUUID()
	if o := f.round(y.AccessToken, roundWire{Notes: []noteWire{mine}}).Outcomes[0]; o.Code != "settled" {
		t.Fatalf("with a new ID: %+v", o)
	}
}

// A creation never moves a note; a change made from it does.
//
// One account in two spaces, A and B, with a note N in A.
//   - N sent with base_revision 0 and space B (what a second copy of the demo, or of a backup, would send):
//     "id_taken"; N is still in A.
//   - N sent with base = its revision and space B: "settled", and N is in B.
//   - N sent with base_revision 0 and space A, an older time: "settled" with the server's note (the same space
//     merges by ID, and the older copy loses).
func TestACreationNeverMovesANote(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	sa, sb := f.space(a.AccessToken, "A"), f.space(a.AccessToken, "B")
	n := aNote(sa.ID, "Mine", "body")
	n.At = past(time.Hour)
	note := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	copyOf := n
	copyOf.Space = sb.ID
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{copyOf}}).Outcomes[0]; o.Code != "id_taken" || o.Note != nil {
		t.Fatalf("a creation moved a note: %+v", o)
	}
	if got := f.pull(a.AccessToken, 0).Notes; len(got) != 1 || got[0].Space != sa.ID {
		t.Fatalf("the note is not in A: %+v", got)
	}
	// In the space it is in, a copy with base 0 merges by ID, and the older one loses.
	older := n
	older.At, older.Data = past(2*time.Hour), object(map[string]any{"schema": 1, "type": "note", "old": true})
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{older}}).Outcomes[0]; o.Code != "settled" || o.Note == nil || o.Note.Space != sa.ID || !sameJSON(o.Note.Data, n.Data) {
		t.Fatalf("an older copy in the same space: %+v", o.Note)
	}
	move := n
	move.Space, move.Base, move.At = sb.ID, note.Revision, past(time.Second)
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{move}}).Outcomes[0]; o.Code != "settled" || o.Note.Space != sb.ID {
		t.Fatalf("a move from the note's revision: %+v", o.Note)
	}
}

// A note that changes space is a deletion for who can't follow it, and only for them.
//
// Spaces A and B. P is in both; Q is only in A. P moves note N from A to B.
//   - Q's round has N in `deleted`: kind "note", space_id A. Q's notes do not have it.
//   - P's other device receives N with space_id B and does NOT receive that deletion.
//   - P moves N back to A: Q receives N again, WITH its text though the text never changed (a note that changes
//     space takes a new text_revision), and no deletion of it.
//   - N's versions are still there after both moves.
func TestNoteMovingBetweenSpaces(t *testing.T) {
	f := newFixture(t)
	spaceA, tokens := f.shared("peter", "quinn")
	p, q := tokens[0], tokens[1]
	other := f.device("peter")
	spaceB := f.space(p, "B").ID
	n := aNote(spaceA, "Moving", "body")
	n.At, n.Text.UpdatedAt = past(time.Hour), past(time.Hour)
	note := f.round(p, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	// Q replaces the text, so that the note has a version.
	edit := n
	edit.Base, edit.Text = note.Revision, &noteTextWire{Title: "Moving", Body: "by Q", UpdatedAt: past(time.Minute), Base: note.TextRevision, Blobs: []blobRefWire{}}
	note = f.round(q, roundWire{Notes: []noteWire{edit}}).Outcomes[0].Note
	qCursor, pCursor := f.pull(q, 0).Next, f.pull(other, 0).Next
	move := n
	move.Text, move.Space, move.Base, move.At = nil, spaceB, note.Revision, past(30*time.Second)
	moved := f.round(p, roundWire{Notes: []noteWire{move}}).Outcomes[0].Note
	qRound := f.pull(q, qCursor)
	if len(qRound.Notes) != 0 || len(qRound.Deleted) != 1 || qRound.Deleted[0].Kind != "note" || qRound.Deleted[0].ID != n.ID || qRound.Deleted[0].Space != spaceA {
		t.Fatalf("Q after the move: %+v %+v", qRound.Notes, qRound.Deleted)
	}
	pRound := f.pull(other, pCursor)
	if len(pRound.Notes) != 1 || pRound.Notes[0].Space != spaceB || len(pRound.Deleted) != 0 {
		t.Fatalf("P's other device after the move: %+v %+v", pRound.Notes, pRound.Deleted)
	}
	back := move
	back.Space, back.Base, back.At = spaceA, moved.Revision, past(10*time.Second)
	f.round(p, roundWire{Notes: []noteWire{back}})
	qBack := f.pull(q, qRound.Next)
	if len(qBack.Notes) != 1 || qBack.Notes[0].Text == nil || qBack.Notes[0].Text.Body != "by Q" || len(qBack.Deleted) != 0 {
		t.Fatalf("Q after the note came back: %+v %+v", qBack.Notes, qBack.Deleted)
	}
	if v := f.versions(p, n.ID); len(v) != 1 {
		t.Fatalf("the versions did not follow the note: %+v", v)
	}
}

// Deleting a note.
//
//   - A deletion from the note's revision: "settled" with `deleted` {kind "note", id, space_id, deleted_at,
//     revision}. Another device receives it in `deleted`. The note's versions are gone.
//   - The same deletion again: the same tombstone, and the head does not move.
//   - A deletion with a stale base and a deleted_at EARLIER than the note's text_updated_at (somebody wrote after
//     the deletion was made): it loses; the outcome carries the note, alive.
//   - A deletion with a stale base and a deleted_at later than both updated_at and text_updated_at: it wins.
//   - A text sent, with a stale base and an older time, for a note that was deleted since: the outcome carries the
//     tombstone; the note stays deleted. The device keeps its text: the server does not (no version without a note).
//   - Deleting a note the server never saw: "settled" with nothing, and no tombstone is written.
func TestNoteDeletion(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	other := f.device("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "T1", "body")
	n.Text.UpdatedAt = past(time.Hour)
	note := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	// A text from a stale base and a later time is kept, and T1 becomes a version.
	t2 := n
	t2.Text = &noteTextWire{Title: "T2", Body: "body", UpdatedAt: past(time.Minute), Blobs: []blobRefWire{}}
	note = f.round(a.AccessToken, roundWire{Notes: []noteWire{t2}}).Outcomes[0].Note
	if v := f.versions(a.AccessToken, n.ID); len(v) != 1 {
		t.Fatalf("no version to delete: %+v", v)
	}
	cursor := f.pull(other, 0).Next
	del := goneWire{Kind: "note", ID: n.ID, At: time.Now().UTC(), Base: note.Revision}
	r := f.round(a.AccessToken, roundWire{Deleted: []goneWire{del}})
	d := r.Outcomes[0].Deleted
	if o := r.Outcomes[0]; o.Code != "settled" || o.Note != nil || d == nil || d.Kind != "note" || d.ID != n.ID || d.Space != space.ID || d.Revision == 0 || d.At.IsZero() {
		t.Fatalf("bad deletion: %+v %+v", o, d)
	}
	if got := f.pull(other, cursor).Deleted; len(got) != 1 || got[0].ID != n.ID {
		t.Fatalf("the other device did not learn of it: %+v", got)
	}
	var versions int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM note_versions WHERE note_id=$1`, n.ID).Scan(&versions); err != nil || versions != 0 {
		t.Fatalf("versions left: %d %v", versions, err)
	}
	again := f.round(a.AccessToken, roundWire{Deleted: []goneWire{del}})
	if g := again.Outcomes[0].Deleted; again.Revision != r.Revision || g == nil || g.Revision != d.Revision {
		t.Fatalf("deleting again changed something: %+v", again)
	}
	// Somebody wrote after the deletion was made: it loses.
	n2 := aNote(space.ID, "Later", "body")
	f.round(a.AccessToken, roundWire{Notes: []noteWire{n2}})
	if o := f.round(a.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: n2.ID, At: past(2 * time.Minute)}}}).Outcomes[0]; o.Note == nil || o.Deleted != nil {
		t.Fatalf("an older deletion won: %+v", o)
	}
	if o := f.round(a.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: n2.ID, At: time.Now().UTC()}}}).Outcomes[0]; o.Note != nil || o.Deleted == nil {
		t.Fatalf("a later deletion lost: %+v", o)
	}
	// A text for a note deleted since, from a stale base and an older time.
	stale := n2
	stale.At = past(time.Hour)
	stale.Text = &noteTextWire{Title: "Late", Body: "text", UpdatedAt: past(time.Hour), Blobs: []blobRefWire{}}
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{stale}}).Outcomes[0]; o.Code != "settled" || o.Note != nil || o.Deleted == nil {
		t.Fatalf("a late text for a deleted note: %+v", o)
	}
	for _, alive := range f.pull(a.AccessToken, 0).Notes {
		if alive.ID == n2.ID {
			t.Fatal("the deleted note came back")
		}
	}
	unknown := newUUID()
	if o := f.round(a.AccessToken, roundWire{Deleted: []goneWire{{Kind: "note", ID: unknown, At: time.Now().UTC()}}}).Outcomes[0]; o.Code != "settled" || o.Note != nil || o.Deleted != nil {
		t.Fatalf("deleting a note never seen: %+v", o)
	}
	var tombstones int
	if err := f.store.DB.QueryRow(`SELECT count(*) FROM content_tombstones WHERE id=$1`, unknown).Scan(&tombstones); err != nil || tombstones != 0 {
		t.Fatalf("a tombstone for a note never seen: %d %v", tombstones, err)
	}
}

// A note leaves its project when the project is not there for it.
//
//   - A note sent with a project of ANOTHER space, or a project that does not exist: "settled", saved with
//     project_id null, and the outcome shows null.
//   - Its project is deleted: the note stays in the space with project_id null, a NEW revision, and the SAME
//     updated_at and updated_by; another device receives it.
//   - A note and its new project in the same request: the link is kept.
func TestNoteLeavesAProjectThatIsNotThere(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	other := f.device("owner")
	space, elsewhere := f.space(a.AccessToken, "Notes"), f.space(a.AccessToken, "Elsewhere")
	away := projectWire{ID: newUUID(), Space: elsewhere.ID, Name: "Away", At: past(time.Minute)}
	f.round(a.AccessToken, roundWire{Projects: []projectWire{away}})
	for _, project := range []string{away.ID, newUUID()} {
		n := aNote(space.ID, "Linked", "body")
		n.Project = ref(project)
		if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0]; o.Code != "settled" || o.Note == nil || o.Note.Project != nil {
			t.Fatalf("a link to a project that is not there was kept: %+v", o.Note)
		}
	}
	here := projectWire{ID: newUUID(), Space: space.ID, Name: "Here", At: past(time.Minute)}
	n := aNote(space.ID, "In a project", "body")
	n.Project = ref(here.ID)
	r := f.round(a.AccessToken, roundWire{Projects: []projectWire{here}, Notes: []noteWire{n}})
	note := r.Outcomes[1].Note
	if note.Project == nil || *note.Project != here.ID {
		t.Fatalf("a note and its new project in one request lost the link: %+v", note)
	}
	cursor := f.pull(other, 0).Next
	f.round(a.AccessToken, roundWire{Deleted: []goneWire{{ID: here.ID, At: time.Now().UTC(), Base: r.Outcomes[0].Project.Revision}}})
	got := f.pull(other, cursor).Notes
	if len(got) != 1 || got[0].Project != nil || got[0].Revision <= note.Revision || !got[0].At.Equal(note.At) || got[0].UpdatedBy == nil || *got[0].UpdatedBy != *note.UpdatedBy {
		t.Fatalf("the note after its project went: %+v, was %+v", got, note)
	}
}

// A project that changes space takes its notes along.
//
// A project with two notes in space A is moved to space B (same account).
//   - Both notes are now in B, with new revisions and their updated_at unchanged; they keep the project.
//   - A note of A that was not in the project stays in A.
func TestProjectMovingTakesItsNotes(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	sa, sb := f.space(a.AccessToken, "A"), f.space(a.AccessToken, "B")
	p := projectWire{ID: newUUID(), Space: sa.ID, Name: "Project", At: past(time.Minute)}
	in1, in2, out := aNote(sa.ID, "One", ""), aNote(sa.ID, "Two", ""), aNote(sa.ID, "Out", "")
	in1.Project, in2.Project = ref(p.ID), ref(p.ID)
	r := f.round(a.AccessToken, roundWire{Projects: []projectWire{p}, Notes: []noteWire{in1, in2, out}})
	before := map[string]*noteWire{}
	for _, o := range r.Outcomes[1:] {
		before[o.ID] = o.Note
	}
	p.Space, p.Base, p.At = sb.ID, r.Outcomes[0].Project.Revision, past(time.Second)
	f.round(a.AccessToken, roundWire{Projects: []projectWire{p}})
	for _, n := range f.pull(a.AccessToken, 0).Notes {
		was := before[n.ID]
		switch n.ID {
		case in1.ID, in2.ID:
			if n.Space != sb.ID || n.Revision <= was.Revision || !n.At.Equal(was.At) || n.Project == nil || *n.Project != p.ID {
				t.Fatalf("a note of the project did not follow it: %+v", n)
			}
		case out.ID:
			if n.Space != sa.ID {
				t.Fatalf("a note outside the project moved: %+v", n)
			}
		}
	}
}

// A space that is deleted takes its notes, except what the same request moved out.
//
// A space with notes N1 and N2. One request moves N2 to another space and deletes the space.
//   - N1 is in `deleted` (kind "note", space_id the deleted space); N2 is alive in the other space.
//   - Sending N1 again later, into another space: "id_taken" (its tombstone belongs to a space that is gone); with
//     a new ID it is "settled".
func TestDeletedSpaceTakesItsNotes(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	doomed, kept := f.space(a.AccessToken, "Doomed"), f.space(a.AccessToken, "Kept")
	n1, n2 := aNote(doomed.ID, "One", ""), aNote(doomed.ID, "Two", "")
	r := f.round(a.AccessToken, roundWire{Notes: []noteWire{n1, n2}})
	move := n2
	move.Text, move.Space, move.Base, move.At = nil, kept.ID, r.Outcomes[1].Note.Revision, past(time.Second)
	f.round(a.AccessToken, roundWire{Since: r.Next, Notes: []noteWire{move}, DeletedSpaces: []tombstoneJSON{{ID: doomed.ID, DeletedAt: time.Now().UTC()}}})
	round := f.pull(a.AccessToken, r.Next)
	if len(round.Deleted) != 1 || round.Deleted[0].ID != n1.ID || round.Deleted[0].Kind != "note" || round.Deleted[0].Space != doomed.ID {
		t.Fatalf("the deleted space's notes: %+v", round.Deleted)
	}
	if len(round.Notes) != 1 || round.Notes[0].ID != n2.ID || round.Notes[0].Space != kept.ID {
		t.Fatalf("the note moved out: %+v", round.Notes)
	}
	again := n1
	again.Space = kept.ID
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{again}}).Outcomes[0]; o.Code != "id_taken" {
		t.Fatalf("a note of a space that is gone, sent again: %+v", o)
	}
	again.ID = newUUID()
	if o := f.round(a.AccessToken, roundWire{Notes: []noteWire{again}}).Outcomes[0]; o.Code != "settled" {
		t.Fatalf("with a new ID: %+v", o)
	}
}

// Notes are of the space: every member reads and writes them.
//
// A shared space where the owner wrote a note.
//   - The member, from since 0 after joining, receives it with its text; updated_by is the owner's membership.
//   - The member changes the text from the text_revision it received: accepted; the owner receives the text with
//     text.updated_by = the member's membership, while the note's updated_by (header) is still the owner's.
//   - The member leaves: the note stays, and both updated_by that named the member are now null.
//   - An outsider writing the note's ID gets "id_taken"; writing into the space, "invalid_space".
func TestNotesBelongToTheSpace(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	ownerM, memberM := f.membershipOf(owner, space), f.membershipOf(member, space)
	_, outsider := f.account("outsider")
	n := aNote(space, "Shared", "by the owner")
	f.round(owner, roundWire{Notes: []noteWire{n}})
	got := f.pull(member, 0).Notes
	if len(got) != 1 || got[0].Text == nil || got[0].UpdatedBy == nil || *got[0].UpdatedBy != ownerM {
		t.Fatalf("the member's copy: %+v", got)
	}
	edit := n
	edit.Base, edit.Text = got[0].Revision, &noteTextWire{Title: "Shared", Body: "by the member", UpdatedAt: past(time.Second), Base: got[0].TextRevision, Blobs: []blobRefWire{}}
	if o := f.round(member, roundWire{Notes: []noteWire{edit}}).Outcomes[0]; o.Code != "settled" || o.Note.Text != nil {
		t.Fatalf("the member's text: %+v", o)
	}
	seen := f.pull(owner, 0).Notes[0]
	if seen.Text.Body != "by the member" || seen.Text.UpdatedBy == nil || *seen.Text.UpdatedBy != memberM || *seen.UpdatedBy != ownerM {
		t.Fatalf("the owner's copy: %+v %+v", seen, seen.Text)
	}
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+memberM, nil, member, 204)
	left := f.pull(owner, 0).Notes
	if len(left) != 1 || left[0].Text.UpdatedBy != nil || left[0].UpdatedBy == nil || *left[0].UpdatedBy != ownerM {
		t.Fatalf("after the member left: %+v %+v", left, left[0].Text)
	}
	theirs := f.space(outsider.AccessToken, "Theirs")
	steal := n
	steal.Space = theirs.ID
	if o := f.round(outsider.AccessToken, roundWire{Notes: []noteWire{steal}}).Outcomes[0]; o.Code != "id_taken" {
		t.Fatalf("an outsider writing the note's ID: %+v", o)
	}
	if o := f.round(outsider.AccessToken, roundWire{Notes: []noteWire{aNote(space, "In", "")}}).Outcomes[0]; o.Code != "invalid_space" {
		t.Fatalf("an outsider writing into the space: %+v", o)
	}
}

// A page is cut by bytes as well as by records, and always moves on.
//
// Limits.PageBytes = 64 KiB, PageRecords = 500. Five notes of 40 KiB each and one of 200 KiB.
//   - No page holds more than one of the 40 KiB notes plus what fits; the 200 KiB note arrives alone in its page:
//     a page always holds at least one record.
//   - The whole round delivers all six, once each.
func TestPagesAreCutByBytes(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageBytes = 64 << 10 })
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	var notes []noteWire
	for i := 0; i < 5; i++ {
		notes = append(notes, aNote(space.ID, fmt.Sprint("Note ", i), strings.Repeat("x", 40<<10)))
	}
	notes = append(notes, aNote(space.ID, "Big", strings.Repeat("y", 200<<10)))
	f.round(a.AccessToken, roundWire{Notes: notes})
	seen := map[string]int{}
	page := f.round(a.AccessToken, roundWire{})
	for {
		if len(page.Notes) != 1 {
			t.Fatalf("a page of %d notes", len(page.Notes))
		}
		for _, n := range page.Notes {
			seen[n.ID]++
		}
		if !page.More {
			break
		}
		page = f.round(a.AccessToken, roundWire{Page: page.Page})
	}
	if len(seen) != 6 {
		t.Fatalf("%d notes delivered, want 6", len(seen))
	}
	for id, times := range seen {
		if times != 1 {
			t.Fatalf("note %s delivered %d times", id, times)
		}
	}
}

// A round sends what a record refers to before the record.
//
// PageRecords = 1. A project and a note in it; the project is renamed after the note's last change, so the
// project's revision is the higher of the two.
//   - The round delivers the project in a page before the note's page, though the project's revision is higher.
//   - With phase 4 the same holds for a note before its task and a task before its subtask: TestRoundSendsParentsFirst.
func TestRoundSendsProjectsBeforeNotes(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 1 })
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	p := projectWire{ID: newUUID(), Space: space.ID, Name: "Project", At: past(time.Minute)}
	n := aNote(space.ID, "In it", "")
	n.Project = ref(p.ID)
	r := f.round(a.AccessToken, roundWire{Projects: []projectWire{p}, Notes: []noteWire{n}})
	p.Name, p.Base, p.At = "Renamed", r.Outcomes[0].Project.Revision, past(time.Second)
	renamed := f.round(a.AccessToken, roundWire{Projects: []projectWire{p}}).Outcomes[0].Project
	if renamed.Revision <= r.Outcomes[1].Note.Revision {
		t.Fatalf("the project is not the newer of the two: %d and %d", renamed.Revision, r.Outcomes[1].Note.Revision)
	}
	var order []string
	page := f.round(a.AccessToken, roundWire{})
	for {
		for range page.Projects {
			order = append(order, "project")
		}
		for range page.Notes {
			order = append(order, "note")
		}
		if !page.More {
			break
		}
		page = f.round(a.AccessToken, roundWire{Page: page.Page})
	}
	if strings.Join(order, ",") != "project,note" {
		t.Fatalf("the round sent %v", order)
	}
}

// device signs in once more to an account: another device of it.
func (f *fixture) device(username string) string {
	f.t.Helper()
	return parse[tokensJSON](f.t, f.call("POST", "/v1/auth/login", map[string]string{"username": username, "password": testPassword}, "", 200)).AccessToken
}

type versionJSON struct {
	ID            string    `json:"id"`
	Title         string    `json:"title"`
	Body          *string   `json:"body"`
	Bytes         int64     `json:"bytes"`
	TextUpdatedAt time.Time `json:"text_updated_at"`
	SavedAt       time.Time `json:"saved_at"`
	Reason        string    `json:"reason"`
	Author        struct {
		MemberID *string `json:"member_id"`
		Name     string  `json:"name"`
	} `json:"author"`
}

// versions lists a note's versions, newest first.
func (f *fixture) versions(token, note string) []versionJSON {
	f.t.Helper()
	return parse[[]versionJSON](f.t, f.call("GET", "/v1/notes/"+note+"/versions", nil, token, 200))
}

// write sends a new text of a note, from the note as the caller last received it, and returns the outcome.
func (f *fixture) write(token string, n noteWire, from *noteWire, title, body string, at time.Time) roundOutcomeWire {
	f.t.Helper()
	n.Base = from.Revision
	n.Text = &noteTextWire{Title: title, Body: body, UpdatedAt: at, Base: from.TextRevision, Blobs: []blobRefWire{}}
	return f.round(token, roundWire{Notes: []noteWire{n}}).Outcomes[0]
}
