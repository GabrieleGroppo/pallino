package httpapi_test

import (
	"fmt"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/httpapi"
)

// Phase 3: the versions of a note's text. The latest change wins, and what it replaced or beat is kept: nothing
// a member wrote is dropped by a conflict.
//
// T1, T2… are texts (title and body) of the same note. "From T1" means with text.base_revision = the
// text_revision the note had with T1. Two accounts are used wherever the window of TestWritingOnKeepsNoVersions
// would otherwise hide a version.

// A text that is replaced becomes a version.
//
// A shared space. The owner writes a note with T1. The member writes T2 from T1.
//   - The member's outcome is "settled", with no text and no saved_version.
//   - The note's versions are one: title and bytes of T1, reason "overwritten", author = the owner's membership
//     and name, text_updated_at = when the owner wrote T1, saved_at = now (within a minute).
//   - Reading that version returns T1's body, byte for byte.
func TestReplacedTextBecomesAVersion(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	n := aNote(space, "T1", "the body of T1")
	t1 := f.round(owner, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	if o := f.write(member, n, t1, "T2", "the body of T2", past(time.Second)); o.Code != "settled" || o.Note.Text != nil || o.SavedVersion != "" {
		t.Fatalf("the member's text: %+v", o)
	}
	list := f.versions(owner, n.ID)
	if len(list) != 1 {
		t.Fatalf("%d versions, want 1", len(list))
	}
	got := list[0]
	if got.Title != "T1" || got.Bytes != int64(len("T1")+len("the body of T1")) || got.Reason != "overwritten" || got.Body != nil ||
		got.Author.MemberID == nil || *got.Author.MemberID != f.membershipOf(owner, space) || got.Author.Name != "owner" ||
		!got.TextUpdatedAt.Equal(n.Text.UpdatedAt) || time.Since(got.SavedAt) > time.Minute {
		t.Fatalf("bad version: %+v", got)
	}
	read := parse[versionJSON](t, f.call("GET", "/v1/notes/"+n.ID+"/versions/"+got.ID, nil, member, 200))
	if read.Body == nil || *read.Body != "the body of T1" {
		t.Fatalf("the version's body: %+v", read)
	}
}

// A text that arrives too late is kept too, and its author is told where.
//
// The owner and the member both hold T1. The owner writes T2 at 10:00 from T1. The member, who has not seen T2,
// sends T3 written at 09:00, from T1.
//   - The member's outcome is "settled"; its note carries `text` = T2 (the server's, for the member to take) and
//     the same text_revision as after the owner's write; saved_version is the ID of a version.
//   - That version is T3, reason "lost", author the member, text_updated_at 09:00.
//   - The note's text is still T2, and its revision did not move: a lost text changes nothing others must pull.
//   - The versions are two: T3 (lost) and T1 (overwritten by T2), newest saved first.
func TestTextThatLosesBecomesAVersion(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	// The member writes T1 (another account than the owner's T2, so that T1 is kept: see TestWritingOnKeepsNoVersions).
	base := time.Now().UTC().Add(-6 * time.Hour).Truncate(time.Microsecond)
	n := aNote(space, "T1", "one")
	n.At, n.Text.UpdatedAt = base, base
	t1 := f.round(member, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	t2 := f.write(owner, n, t1, "T2", "two", base.Add(2*time.Hour)).Note

	lost := f.write(member, n, t1, "T3", "three", base.Add(time.Hour))
	if lost.Code != "settled" || lost.Note.Text == nil || lost.Note.Text.Title != "T2" || lost.Note.TextRevision != t2.TextRevision || lost.Note.Revision != t2.Revision || lost.SavedVersion == "" {
		t.Fatalf("the text that lost: %+v %+v", lost, lost.Note)
	}
	list := f.versions(owner, n.ID)
	if len(list) != 2 || list[0].ID != lost.SavedVersion || list[0].Title != "T3" || list[0].Reason != "lost" || *list[0].Author.MemberID != f.membershipOf(member, space) ||
		!list[0].TextUpdatedAt.Equal(base.Add(time.Hour)) || list[1].Title != "T1" || list[1].Reason != "overwritten" {
		t.Fatalf("bad versions: %+v", list)
	}
	if now := f.pull(owner, 0).Notes[0]; now.Text.Title != "T2" || now.Revision != t2.Revision {
		t.Fatalf("the note changed: %+v", now)
	}
}

// Without a common base, the later text wins, and the earlier is kept.
//
// As above, but the member's T3 was written at 11:00.
//   - The member's outcome has no text and no saved_version: T3 is the note's text.
//   - T2 is a version, reason "overwritten", author the owner.
//   - The owner's next round delivers the note with text T3, text.updated_by the member.
func TestLaterTextWinsAndTheEarlierIsKept(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	// The member writes T1 (another account than the owner's T2, so that T1 is kept: see TestWritingOnKeepsNoVersions).
	base := time.Now().UTC().Add(-6 * time.Hour).Truncate(time.Microsecond)
	n := aNote(space, "T1", "one")
	n.At, n.Text.UpdatedAt = base, base
	t1 := f.round(member, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	t2 := f.write(owner, n, t1, "T2", "two", base.Add(2*time.Hour)).Note

	_ = t2
	won := f.write(member, n, t1, "T3", "three", base.Add(3*time.Hour))
	if won.Code != "settled" || won.Note.Text != nil || won.SavedVersion != "" {
		t.Fatalf("the later text: %+v", won)
	}
	list := f.versions(owner, n.ID)
	if len(list) < 1 || list[0].Title != "T2" || list[0].Reason != "overwritten" || *list[0].Author.MemberID != f.membershipOf(owner, space) {
		t.Fatalf("T2 is not kept: %+v", list)
	}
	if now := f.pull(owner, 0).Notes[0]; now.Text.Title != "T3" || *now.Text.UpdatedBy != f.membershipOf(member, space) {
		t.Fatalf("the owner's copy: %+v", now.Text)
	}
}

// Who goes on writing does not pile up versions.
//
// One account writes T1, then T2 from T1, then T3 from T2, a few seconds apart.
//   - The note has no versions: each replaced its own author's text, from it, within Limits.VersionWindow.
//   - The note's text_accepted_at is moved 11 minutes back in the database; T4 from T3 keeps T3 as a version.
//   - A text replaced by ANOTHER account is kept whatever the time (TestReplacedTextBecomesAVersion).
//   - A text replaced by the same account with a STALE base (its other device) is kept whatever the time.
func TestWritingOnKeepsNoVersions(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	space := f.space(a.AccessToken, "Notes")
	n := aNote(space.ID, "T1", "one")
	cur := f.round(a.AccessToken, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	for _, title := range []string{"T2", "T3"} {
		cur = f.write(a.AccessToken, n, cur, title, title, past(time.Second)).Note
	}
	if list := f.versions(a.AccessToken, n.ID); len(list) != 0 {
		t.Fatalf("who goes on writing piled up versions: %+v", list)
	}
	if _, err := f.store.DB.Exec(`UPDATE notes SET text_accepted_at=now()-interval '11 minutes' WHERE id=$1`, n.ID); err != nil {
		t.Fatal(err)
	}
	t3 := cur
	f.write(a.AccessToken, n, cur, "T4", "four", past(time.Second))
	if list := f.versions(a.AccessToken, n.ID); len(list) != 1 || list[0].Title != "T3" {
		t.Fatalf("after the window: %+v", list)
	}
	// Its other device, from T3: a stale base, decided by time, and T4 is kept.
	f.write(f.device("owner"), n, t3, "T5", "five", time.Now().UTC())
	if list := f.versions(a.AccessToken, n.ID); len(list) != 2 || list[0].Title != "T4" {
		t.Fatalf("a text replaced from a stale base: %+v", list)
	}
}

// The same text is never kept twice in a row, and a text equal to the note's is not a conflict.
//
//   - The losing request of TestTextThatLosesBecomesAVersion sent again: still two versions, and the outcome
//     carries the same saved_version.
//   - A text equal to the server's (same title and body), with a stale base and any time: no version, no new
//     revision, an outcome without text.
func TestSameTextIsKeptOnce(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	// The member writes T1 (another account than the owner's T2, so that T1 is kept: see TestWritingOnKeepsNoVersions).
	base := time.Now().UTC().Add(-6 * time.Hour).Truncate(time.Microsecond)
	n := aNote(space, "T1", "one")
	n.At, n.Text.UpdatedAt = base, base
	t1 := f.round(member, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	t2 := f.write(owner, n, t1, "T2", "two", base.Add(2*time.Hour)).Note

	first := f.write(member, n, t1, "T3", "three", base.Add(time.Hour))
	again := f.write(member, n, t1, "T3", "three", base.Add(time.Hour))
	if again.SavedVersion != first.SavedVersion || len(f.versions(owner, n.ID)) != 2 {
		t.Fatalf("the same lost text was kept twice: %s and %s", first.SavedVersion, again.SavedVersion)
	}
	head := f.round(owner, roundWire{}).Revision
	same := f.write(member, n, t1, "T2", "two", time.Now().UTC())
	if same.Note.Text != nil || same.SavedVersion != "" || same.Note.Revision != t2.Revision || len(f.versions(owner, n.ID)) != 2 || f.round(owner, roundWire{}).Revision != head {
		t.Fatalf("a text equal to the server's: %+v", same)
	}
}

// A note keeps its last Limits.NoteVersions versions.
//
// Limits.NoteVersions = 3. Two accounts replace each other's text six times.
//   - The note has 3 versions: the three saved last.
func TestVersionsAreCapped(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.NoteVersions = 3 })
	space, tokens := f.shared("owner", "member")
	n := aNote(space, "T0", "0")
	cur := f.round(tokens[0], roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	for i := 1; i <= 6; i++ {
		cur = f.write(tokens[i%2], n, cur, fmt.Sprint("T", i), fmt.Sprint(i), past(time.Duration(10-i)*time.Second)).Note
	}
	var titles []string
	for _, v := range f.versions(tokens[0], n.ID) {
		titles = append(titles, v.Title)
	}
	if strings.Join(titles, ",") != "T5,T4,T3" {
		t.Fatalf("versions kept: %v", titles)
	}
}

// Reading versions.
//
// A note with three versions by two authors, one of whom then left the space.
//   - GET versions: 200, newest saved first; each has id, title, bytes (of title and body), text_updated_at,
//     saved_at, reason, author {member_id, name}, and NO body.
//   - The author who left has member_id null and the name they had in the space.
//   - GET one version: the same fields and the body.
//   - Limits and types: a list of 50 versions of 1 MiB texts is small, because bodies are not in it.
func TestVersionsAreListedAndRead(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	big := func(c string) string { return strings.Repeat(c, 300<<10) }
	n := aNote(space, "T1", big("1"))
	cur := f.round(owner, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	cur = f.write(member, n, cur, "T2", big("2"), past(3*time.Second)).Note
	cur = f.write(owner, n, cur, "T3", big("3"), past(2*time.Second)).Note
	f.write(member, n, cur, "T4", big("4"), past(time.Second))
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(member, space), nil, member, 204)
	// Three versions of 300 KB each: the list carries none of their bodies.
	raw := f.call("GET", "/v1/notes/"+n.ID+"/versions", nil, owner, 200)
	if len(raw) > 4<<10 || strings.Contains(string(raw), `"body"`) {
		t.Fatalf("the list holds bodies: %d bytes", len(raw))
	}
	list := parse[[]versionJSON](t, raw)
	var titles []string
	for i, v := range list {
		titles = append(titles, v.Title)
		if v.Bytes != int64(2+300<<10) || v.TextUpdatedAt.IsZero() || v.SavedAt.IsZero() || v.Reason != "overwritten" || (i > 0 && v.SavedAt.After(list[i-1].SavedAt)) {
			t.Fatalf("bad version: %+v", v)
		}
	}
	if strings.Join(titles, ",") != "T3,T2,T1" {
		t.Fatalf("versions: %v", titles)
	}
	if left := list[1].Author; left.MemberID != nil || left.Name != "member" {
		t.Fatalf("the author who left: %+v", left)
	}
	if stayed := list[0].Author; stayed.MemberID == nil || stayed.Name != "owner" {
		t.Fatalf("the author who stayed: %+v", stayed)
	}
	one := parse[versionJSON](t, f.call("GET", "/v1/notes/"+n.ID+"/versions/"+list[1].ID, nil, owner, 200))
	if one.Body == nil || *one.Body != big("2") || one.Title != "T2" || one.Bytes != list[1].Bytes || one.Reason != list[1].Reason {
		t.Fatalf("one version: %s", one.Title)
	}
}

// Bringing a version back.
//
// A note whose text is T3, with versions T1 and T2. A member restores T1.
//   - 200 with {"note": …}: text = T1 with updated_at = now and updated_by = the caller; a new revision and
//     text_revision; the header untouched.
//   - T3 is now a version, reason "overwritten", even if the caller wrote T3 seconds ago.
//   - T1 is still in the list. The other member's round delivers the note with text T1.
//   - Restoring T1 again (it is the current text): 200 with the same revision; nothing new in the list.
//   - A device that held T3 and sends T4 from T3's text_revision after the restore: decided like any other write
//     (stale base, so by time).
func TestRestoringAVersion(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	n := aNote(space, "T1", "one")
	cur := f.round(owner, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	cur = f.write(member, n, cur, "T2", "two", past(30*time.Second)).Note
	t3 := f.write(owner, n, cur, "T3", "three", past(20*time.Second)).Note
	var t1 string
	for _, v := range f.versions(member, n.ID) {
		if v.Title == "T1" {
			t1 = v.ID
		}
	}
	type restored struct {
		Note noteWire `json:"note"`
	}
	cursor := f.pull(owner, 0).Next
	r := parse[restored](t, f.call("POST", "/v1/notes/"+n.ID+"/versions/"+t1+"/restore", nil, member, 200)).Note
	if r.Text == nil || r.Text.Title != "T1" || r.Text.Body != "one" || time.Since(r.Text.UpdatedAt) > time.Minute || *r.Text.UpdatedBy != f.membershipOf(member, space) ||
		r.Revision <= t3.Revision || r.TextRevision != r.Revision || !r.At.Equal(t3.At) || !sameJSON(r.Data, t3.Data) {
		t.Fatalf("the restored note: %+v %+v", r, r.Text)
	}
	after := f.versions(member, n.ID)
	if len(after) != 3 || after[0].Title != "T3" || after[0].Reason != "overwritten" {
		t.Fatalf("after the restore: %+v", after)
	}
	if got := f.pull(owner, cursor).Notes; len(got) != 1 || got[0].Text == nil || got[0].Text.Title != "T1" {
		t.Fatalf("the other member's round: %+v", got)
	}
	again := parse[restored](t, f.call("POST", "/v1/notes/"+n.ID+"/versions/"+t1+"/restore", nil, member, 200)).Note
	if again.Revision != r.Revision || len(f.versions(member, n.ID)) != 3 {
		t.Fatalf("restoring the current text changed something: %+v", again)
	}
	// A device that held T3: from its text_revision, a stale base decided by time.
	if lost := f.write(owner, n, t3, "T4", "four", past(10*time.Second)); lost.SavedVersion == "" || lost.Note.Text == nil || lost.Note.Text.Title != "T1" {
		t.Fatalf("an older text after the restore: %+v", lost)
	}
	if won := f.write(owner, n, t3, "T4b", "four", time.Now().UTC()); won.SavedVersion != "" || won.Note.Text != nil {
		t.Fatalf("a later text after the restore: %+v", won)
	}
}

// Versions are for who can see the note.
//
//   - An outsider listing, reading or restoring: 404 not_found. A member who was removed: 404.
//   - A note that does not exist, a note that was deleted (its versions went with it), a version of another note,
//     an unknown version: 404.
//   - A note or version ID that is not a UUID: 400 invalid_input. No token: 401.
//   - A note moved to another space: its versions are read by the members of the space it is in now, and no
//     longer by who is only in the space it left.
func TestVersionsAreForWhoSeesTheNote(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member", "removed")
	owner, member, removed := tokens[0], tokens[1], tokens[2]
	_, outsider := f.account("outsider")
	n := aNote(space, "T1", "one")
	cur := f.round(owner, roundWire{Notes: []noteWire{n}}).Outcomes[0].Note
	cur = f.write(member, n, cur, "T2", "two", past(time.Second)).Note
	version := f.versions(owner, n.ID)[0].ID
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(removed, space), nil, owner, 204)
	paths := func(note, version string) []struct{ method, path string } {
		return []struct{ method, path string }{
			{"GET", "/v1/notes/" + note + "/versions"},
			{"GET", "/v1/notes/" + note + "/versions/" + version},
			{"POST", "/v1/notes/" + note + "/versions/" + version + "/restore"},
		}
	}
	for _, token := range []string{outsider.AccessToken, removed} {
		for _, p := range paths(n.ID, version) {
			f.call(p.method, p.path, nil, token, 404)
		}
	}
	other := aNote(space, "Other", "x")
	otherNote := f.round(owner, roundWire{Notes: []noteWire{other}}).Outcomes[0].Note
	f.write(member, other, otherNote, "Other 2", "y", past(time.Second))
	for _, p := range paths(newUUID(), version) {
		f.call(p.method, p.path, nil, owner, 404)
	}
	for _, p := range paths(other.ID, version)[1:] {
		f.call(p.method, p.path, nil, owner, 404)
	}
	for _, p := range paths(n.ID, newUUID())[1:] {
		f.call(p.method, p.path, nil, owner, 404)
	}
	for _, p := range append(paths("not-a-uuid", version), paths(n.ID, "not-a-uuid")[1:]...) {
		f.call(p.method, p.path, nil, owner, 400)
	}
	for _, p := range paths(n.ID, version) {
		f.call(p.method, p.path, nil, "", 401)
	}
	// Moved to a space only the owner is in: its versions go with it.
	elsewhere := f.space(owner, "Elsewhere").ID
	move := n
	move.Text, move.Space, move.Base, move.At = nil, elsewhere, cur.Revision, past(time.Millisecond)
	f.round(owner, roundWire{Notes: []noteWire{move}})
	f.call("GET", "/v1/notes/"+n.ID+"/versions", nil, member, 404)
	if list := f.versions(owner, n.ID); len(list) != 1 {
		t.Fatalf("the versions did not follow the note: %+v", list)
	}
	// Deleted: its versions went with it.
	if gone := f.round(owner, roundWire{Deleted: []goneWire{{Kind: "note", ID: other.ID, At: time.Now().UTC()}}}).Outcomes[0]; gone.Deleted == nil {
		t.Fatalf("the other note was not deleted: %+v", gone)
	}
	f.call("GET", "/v1/notes/"+other.ID+"/versions", nil, owner, 404)
}
