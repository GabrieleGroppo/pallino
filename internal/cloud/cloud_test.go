package cloud

import (
	"crypto/sha256"
	"encoding/base64"
	"errors"
	"fmt"
	"math"
	"strings"
	"testing"
	"time"
)

// The rules of the domain that need no database. They run without PostgreSQL, in milliseconds: every case of a
// rule belongs here, and the tests of internal/httpapi only prove that the rule is the one applied.

// The permission table, row by row.
func TestCan(t *testing.T) {
	all := []Action{ActContent, ActSeeMembers, ActSpaceMeta, ActLook, ActInvite, ActRemoveMember, ActDeleteSpace, ActLeave, ActRenameSelf, ActRenameOthers}
	allowed := map[string]map[Action]bool{
		RoleOwner:  {ActContent: true, ActSeeMembers: true, ActSpaceMeta: true, ActInvite: true, ActRemoveMember: true, ActDeleteSpace: true, ActRenameSelf: true, ActRenameOthers: true},
		RoleMember: {ActContent: true, ActSeeMembers: true, ActLook: true, ActLeave: true, ActRenameSelf: true},
		"viewer":   {},
		"":         {},
	}
	for role, can := range allowed {
		for _, action := range all {
			if got := Can(role, action); got != can[action] {
				t.Errorf("Can(%q, %d) = %v, want %v", role, action, got, can[action])
			}
		}
	}
}

// Which looks a client can send: one of the eight palettes, 0 included, and the time it was chosen.
func TestLookValid(t *testing.T) {
	at := time.Date(2026, 12, 23, 18, 0, 0, 0, time.UTC)
	for palette := -1; palette <= 8; palette++ {
		if got, want := (Look{Palette: palette, UpdatedAt: at}).Valid(), palette >= 0 && palette <= 7; got != want {
			t.Errorf("palette %d: valid %v, want %v", palette, got, want)
		}
	}
	if (Look{Palette: 3}).Valid() {
		t.Error("a look with no time is valid")
	}
}

// The limits a client is told are the ones of docs/API.md.
func TestDefaultLimits(t *testing.T) {
	l := DefaultLimits
	if l.BodyBytes != 4<<20 || l.Writes != 200 || l.PageRecords != 500 || l.PageBytes != 2<<20 ||
		l.NoteTitleChars != 500 || l.NoteTextBytes != 1<<20 || l.NoteDataBytes != 4<<10 || l.TaskDataBytes != 16<<10 ||
		l.NoteBlobs != 100 || l.BlobBytes != 10<<20 || l.SpaceBlobBytes != 1<<30 ||
		l.SpaceMembers != 50 || l.SpaceInvitations != 20 || l.NoteVersions != 50 || l.AccountKeys != 20 || l.KeyPage != 200 {
		t.Fatalf("limits changed without docs/API.md: %+v", l)
	}
}

// Decide, one row per case. now is fixed; "stored" is revision 7 at 10:00.
//
//	base  at      stored            accept  stamp
//	0     09:00   zero (never seen) yes     09:00        a creation
//	7     09:00   7 @ 10:00         yes     09:00        causal, clock behind
//	7     now+1h  7 @ 10:00         yes     now          causal, clock ahead: clamped
//	3     10:01   7 @ 10:00         yes     10:01        stale base, later
//	3     10:00   7 @ 10:00         no                   stale base, a tie keeps the server's
//	3     09:59   7 @ 10:00         no                   stale base, earlier
//	3     now+1h  7 @ 10:00         no                   stale base, future: never wins
//	0     10:01   7 @ 10:00         yes     10:01        a second creation of a known ID is a stale base
//	8     09:00   7 @ 10:00         no                   a base ahead is not causal (the request was refused with
//	                                                     reset_required before reaching Decide; here it only loses)
//
// And: an accepted stamp with nanoseconds is truncated to the microsecond; a stamp is in UTC.
func TestDecide(t *testing.T) {
	day := time.Date(2026, 11, 16, 0, 0, 0, 0, time.UTC)
	at := func(h, m int) time.Time { return day.Add(time.Duration(h)*time.Hour + time.Duration(m)*time.Minute) }
	now := at(12, 0)
	stored := Stored{Revision: 7, At: at(10, 0)}
	for _, c := range []struct {
		name    string
		base    int64
		at      time.Time
		current Stored
		accept  bool
		stamp   time.Time
	}{
		{"a creation", 0, at(9, 0), Stored{}, true, at(9, 0)},
		{"causal, clock behind", 7, at(9, 0), stored, true, at(9, 0)},
		{"causal, clock ahead: clamped", 7, now.Add(time.Hour), stored, true, now},
		{"stale base, later", 3, at(10, 1), stored, true, at(10, 1)},
		{"stale base, a tie keeps the server's", 3, at(10, 0), stored, false, time.Time{}},
		{"stale base, earlier", 3, at(9, 59), stored, false, time.Time{}},
		{"stale base, future: never wins", 3, now.Add(time.Hour), stored, false, time.Time{}},
		{"a second creation of a known ID is a stale base", 0, at(10, 1), stored, true, at(10, 1)},
		{"a base ahead is not causal", 8, at(9, 0), stored, false, time.Time{}},
		{"stale base, a tie within the microsecond keeps the server's", 3, at(10, 0).Add(500 * time.Nanosecond), stored, false, time.Time{}},
	} {
		accept, stamp := Decide(c.base, c.at, c.current, now)
		if accept != c.accept || (accept && !stamp.Equal(c.stamp)) {
			t.Errorf("%s: Decide = %v %v, want %v %v", c.name, accept, stamp, c.accept, c.stamp)
		}
	}
	// An accepted stamp is in UTC and keeps at most microseconds, what PostgreSQL keeps.
	rome := time.FixedZone("Rome", 3600)
	accept, stamp := Decide(7, at(9, 0).Add(1234567*time.Nanosecond).In(rome), stored, now)
	if !accept || stamp.Location() != time.UTC || !stamp.Equal(at(9, 0).Add(1234*time.Microsecond)) {
		t.Fatalf("stamp %v (%v), want %v in UTC", stamp, stamp.Location(), at(9, 0).Add(1234*time.Microsecond))
	}
	if _, stamp = Decide(7, now.Add(time.Hour), stored, now.In(rome)); stamp.Location() != time.UTC {
		t.Fatalf("a clamped stamp is not in UTC: %v", stamp)
	}
}

// NoteFault: one note per reason, in the order of the comment of NoteFault, and a note with two faults answers
// the first. Fine: an empty title, an empty body, a title of exactly the limit, no text, data `{}`, a body with
// "\r\n" (the server does not rewrite line ends). Faults: data `[]`, `"x"`, `null`, empty, two JSON values, an
// object one byte past the limit; a title with "\n", "\r" or NUL, or invalid UTF-8; title+body one byte past the
// limit; a blob file in uppercase hex, with an extension not in BlobTypes, listed twice; negative w, h or bytes.
func TestNoteFault(t *testing.T) {
	l := DefaultLimits
	hash := strings.Repeat("ab", 32)
	at := time.Date(2026, 11, 16, 10, 0, 0, 0, time.UTC)
	good := func() NoteState {
		return NoteState{ID: "n", SpaceID: "s", UpdatedAt: at, Data: []byte(`{"type":"note"}`),
			Text: &NoteText{Title: "Title", Body: "Body", UpdatedAt: at, Blobs: []BlobRef{{File: hash + ".webp", W: 10, H: 10, Bytes: 100}}}}
	}
	fine := map[string]func(*NoteState){
		"as it is":                  func(n *NoteState) {},
		"an empty title":            func(n *NoteState) { n.Text.Title = "" },
		"an empty body":             func(n *NoteState) { n.Text.Body = "" },
		"a title of exactly limit":  func(n *NoteState) { n.Text.Title = strings.Repeat("è", l.NoteTitleChars) },
		"no text":                   func(n *NoteState) { n.Text = nil },
		"data {}":                   func(n *NoteState) { n.Data = []byte(" {} ") },
		"a body with CRLF":          func(n *NoteState) { n.Text.Body = "a\r\nb" },
		"data of exactly the limit": func(n *NoteState) { n.Data = []byte(`{"x":"` + strings.Repeat("a", l.NoteDataBytes-8) + `"}`) },
	}
	for name, change := range fine {
		n := good()
		change(&n)
		if got := NoteFault(n, l); got != "" {
			t.Errorf("%s: fault %q", name, got)
		}
	}
	faults := []struct {
		name, want string
		change     func(*NoteState)
	}{
		{"zero updated_at", "updated_at", func(n *NoteState) { n.UpdatedAt = time.Time{} }},
		{"negative base", "base_revision", func(n *NoteState) { n.BaseRevision = -1 }},
		{"data []", "data", func(n *NoteState) { n.Data = []byte(`[]`) }},
		{"data string", "data", func(n *NoteState) { n.Data = []byte(`"x"`) }},
		{"data null", "data", func(n *NoteState) { n.Data = []byte(`null`) }},
		{"data empty", "data", func(n *NoteState) { n.Data = nil }},
		{"data two values", "data", func(n *NoteState) { n.Data = []byte(`{} {}`) }},
		{"data past the limit", "data", func(n *NoteState) { n.Data = []byte(`{"x":"` + strings.Repeat("a", l.NoteDataBytes-7) + `"}`) }},
		{"zero text updated_at", "text.updated_at", func(n *NoteState) { n.Text.UpdatedAt = time.Time{} }},
		{"negative text base", "text.base_revision", func(n *NoteState) { n.Text.BaseRevision = -1 }},
		{"title with LF", "title", func(n *NoteState) { n.Text.Title = "a\nb" }},
		{"title with CR", "title", func(n *NoteState) { n.Text.Title = "a\rb" }},
		{"title with NUL", "title", func(n *NoteState) { n.Text.Title = "a\x00b" }},
		{"title not UTF-8", "title", func(n *NoteState) { n.Text.Title = "a\xffb" }},
		{"title past the limit", "title", func(n *NoteState) { n.Text.Title = strings.Repeat("a", l.NoteTitleChars+1) }},
		{"body with NUL", "body", func(n *NoteState) { n.Text.Body = "a\x00b" }},
		{"body not UTF-8", "body", func(n *NoteState) { n.Text.Body = "a\xffb" }},
		{"text past the limit", "body", func(n *NoteState) {
			n.Text.Body = strings.Repeat("a", int(l.NoteTextBytes)-len(n.Text.Title)+1)
		}},
		{"too many blobs", "blobs", func(n *NoteState) {
			n.Text.Blobs = nil
			for i := 0; i <= l.NoteBlobs; i++ {
				n.Text.Blobs = append(n.Text.Blobs, BlobRef{File: fmt.Sprintf("%064x.png", i)})
			}
		}},
		{"blob in uppercase hex", "blobs", func(n *NoteState) { n.Text.Blobs[0].File = strings.ToUpper(hash) + ".webp" }},
		{"blob of another type", "blobs", func(n *NoteState) { n.Text.Blobs[0].File = hash + ".svg" }},
		{"blob twice", "blobs", func(n *NoteState) { n.Text.Blobs = append(n.Text.Blobs, n.Text.Blobs[0]) }},
		{"blob negative w", "blobs", func(n *NoteState) { n.Text.Blobs[0].W = -1 }},
		{"blob negative h", "blobs", func(n *NoteState) { n.Text.Blobs[0].H = -1 }},
		{"blob negative bytes", "blobs", func(n *NoteState) { n.Text.Blobs[0].Bytes = -1 }},
		{"two faults answer the first", "base_revision", func(n *NoteState) { n.BaseRevision = -1; n.Text.Title = "a\nb" }},
	}
	for _, c := range faults {
		n := good()
		c.change(&n)
		if got := NoteFault(n, l); got != c.want {
			t.Errorf("%s: fault %q, want %q", c.name, got, c.want)
		}
	}
}

// TextHash: equal for equal title and body; different when a character moves from the end of the title to the
// start of the body ("ab","c" against "a","bc"); different for an empty title against an empty body with the same
// text; it does not change with BlobRefs (they are not part of it).
func TestTextHash(t *testing.T) {
	if first, again := TextHash("Title", "Body"), TextHash("Title", "Body"); first != again {
		t.Fatal("the same text hashes differently")
	}
	if TextHash("ab", "c") == TextHash("a", "bc") {
		t.Fatal("a character moved from title to body keeps the hash")
	}
	if TextHash("", "text") == TextHash("text", "") {
		t.Fatal("an empty title and an empty body hash the same")
	}
	want := sha256.Sum256([]byte("Title\x00Body"))
	if TextHash("Title", "Body") != want {
		t.Fatal("not the SHA-256 of title, NUL and body")
	}
}

// TaskFault: one task per reason, in the order of its comment. Fine: no links, data `{}`, a parent that is
// another task.
func TestTaskFault(t *testing.T) {
	l := DefaultLimits
	at := time.Date(2026, 11, 16, 10, 0, 0, 0, time.UTC)
	good := func() TaskState {
		return TaskState{ID: "t", SpaceID: "s", ProjectID: "p", NoteID: "n", UpdatedAt: at, BaseRevision: 3,
			Data: []byte(`{"schema":1,"title":"Write","done":false}`)}
	}
	fine := map[string]func(*TaskState){
		"as it is":                  func(t *TaskState) {},
		"no links":                  func(t *TaskState) { t.ProjectID, t.NoteID, t.ParentID = "", "", "" },
		"data {}":                   func(t *TaskState) { t.Data = []byte(" {} ") },
		"a parent that is another":  func(t *TaskState) { t.ParentID = "other" },
		"base 0":                    func(t *TaskState) { t.BaseRevision = 0 },
		"data of exactly the limit": func(t *TaskState) { t.Data = []byte(`{"x":"` + strings.Repeat("a", l.TaskDataBytes-8) + `"}`) },
	}
	for name, change := range fine {
		task := good()
		change(&task)
		if got := TaskFault(task, l); got != "" {
			t.Errorf("%s: fault %q", name, got)
		}
	}
	faults := []struct {
		name, want string
		change     func(*TaskState)
	}{
		{"zero updated_at", "updated_at", func(t *TaskState) { t.UpdatedAt = time.Time{} }},
		{"negative base", "base_revision", func(t *TaskState) { t.BaseRevision = -1 }},
		{"data []", "data", func(t *TaskState) { t.Data = []byte(`[]`) }},
		{"data string", "data", func(t *TaskState) { t.Data = []byte(`"x"`) }},
		{"data null", "data", func(t *TaskState) { t.Data = []byte(`null`) }},
		{"data empty", "data", func(t *TaskState) { t.Data = nil }},
		{"data two values", "data", func(t *TaskState) { t.Data = []byte(`{} {}`) }},
		{"data past the limit", "data", func(t *TaskState) { t.Data = []byte(`{"x":"` + strings.Repeat("a", l.TaskDataBytes-7) + `"}`) }},
		{"its own parent", "parent_id", func(t *TaskState) { t.ParentID = t.ID }},
		{"two faults answer the first", "updated_at", func(t *TaskState) { t.UpdatedAt = time.Time{}; t.ParentID = t.ID }},
		{"data before parent", "data", func(t *TaskState) { t.Data = []byte(`[]`); t.ParentID = t.ID }},
	}
	for _, c := range faults {
		task := good()
		c.change(&task)
		if got := TaskFault(task, l); got != c.want {
			t.Errorf("%s: fault %q, want %q", c.name, got, c.want)
		}
	}
}

// Page: ParsePage(p.String()) gives p back for every stage, with revision 0 and a large one, with an empty key and
// a key of kind+ID+space; the string is base64url without padding and at most 512 characters. ParsePage refuses
// with ErrInvalid: "", "!!", valid base64 of "{}", an unknown stage, a negative until or revision, 513 characters.
func TestPage(t *testing.T) {
	key := "note:" + "6f0c9a8e-1b2c-4d3e-8f4a-5b6c7d8e9f00" + ":" + "0a1b2c3d-4e5f-4a6b-8c7d-8e9fa0b1c2d3"
	for _, stage := range Stages {
		for _, p := range []Page{
			{Until: 0, Stage: stage, Revision: 0, Key: ""},
			{Until: math.MaxInt64, Stage: stage, Revision: math.MaxInt64, Key: key},
			{Until: 128, Stage: stage, Revision: 121, Key: "6f0c9a8e-1b2c-4d3e-8f4a-5b6c7d8e9f00"},
		} {
			s := p.String()
			if len(s) > 512 || strings.ContainsAny(s, "+/=") {
				t.Fatalf("%+v travels as %q: not base64url without padding within 512 characters", p, s)
			}
			if _, err := base64.RawURLEncoding.DecodeString(s); err != nil {
				t.Fatalf("%q is not base64url: %v", s, err)
			}
			back, err := ParsePage(s)
			if err != nil || back != p {
				t.Fatalf("ParsePage(%q) = %+v, %v; want %+v", s, back, err, p)
			}
		}
	}
	encode := func(s string) string { return base64.RawURLEncoding.EncodeToString([]byte(s)) }
	valid := Page{Until: 5, Stage: StageProjects, Revision: 3, Key: "k"}.String()
	for _, s := range []string{
		"",
		"!!",
		encode("{}"),
		encode(`{"u":5,"s":"folders","r":3,"k":"k"}`),
		encode(`{"u":-1,"s":"projects","r":3,"k":"k"}`),
		encode(`{"u":5,"s":"projects","r":-3,"k":"k"}`),
		encode(`{"u":5,"s":"projects","r":3,"k":"k","x":1}`),
		encode(`{"u":5,"s":"projects","r":3,"k":"k"} {}`),
		encode("nonsense"),
		valid + "=",
		strings.Repeat("A", 513),
	} {
		if p, err := ParsePage(s); !errors.Is(err, ErrInvalid) {
			t.Errorf("ParsePage(%q) = %+v, %v; want ErrInvalid", s, p, err)
		}
	}
}

// ValidBlobFile: "<64 lowercase hex>.webp|png|jpg|jpeg|gif" gives the hash; refused: uppercase hex, 63 or 65
// characters, no extension, another extension, a path ("a/b.png"), an empty string.
// SniffBlobType: the first bytes of a WebP ("RIFF....WEBP"), a PNG, a JPEG and a GIF (87a and 89a) give their
// type; an empty slice, text, an SVG, a RIFF that is a WAV give "".
func TestBlobNamesAndTypes(t *testing.T) {
	hash := strings.Repeat("0123456789abcdef", 4)
	for _, ext := range []string{"webp", "png", "jpg", "jpeg", "gif"} {
		if got, ok := ValidBlobFile(hash + "." + ext); !ok || got != hash {
			t.Errorf("%s.%s refused: %q %v", hash, ext, got, ok)
		}
	}
	for _, file := range []string{
		strings.ToUpper(hash) + ".png", hash[:63] + ".png", hash + "0.png", hash, hash + ".", hash + ".svg", hash + ".PNG",
		"a/b.png", "../" + hash + ".png", hash + ".png/x", "",
	} {
		if got, ok := ValidBlobFile(file); ok || got != "" {
			t.Errorf("%q accepted: %q", file, got)
		}
	}
	for want, head := range map[string][]byte{
		"image/webp": []byte("RIFF\x1a\x00\x00\x00WEBPVP8L\x0d\x00\x00\x00"),
		"image/png":  []byte("\x89PNG\r\n\x1a\n\x00\x00\x00\x0dIHDR"),
		"image/jpeg": {0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 'J', 'F', 'I', 'F'},
		"image/gif":  []byte("GIF89a\x01\x00\x01\x00"),
	} {
		if got := SniffBlobType(head); got != want {
			t.Errorf("%q sniffed as %q, want %q", head, got, want)
		}
		if _, ok := BlobTypes[want]; !ok {
			t.Errorf("%s is not among BlobTypes", want)
		}
	}
	if got := SniffBlobType([]byte("GIF87a\x01\x00")); got != "image/gif" {
		t.Errorf("GIF87a sniffed as %q", got)
	}
	for name, head := range map[string][]byte{
		"empty":        {},
		"nil":          nil,
		"text":         []byte("hello, world"),
		"svg":          []byte(`<svg xmlns="http://www.w3.org/2000/svg"/>`),
		"wav":          []byte("RIFF\x24\x08\x00\x00WAVEfmt "),
		"short riff":   []byte("RIFF\x00\x00"),
		"html":         []byte("<!doctype html><html>"),
		"half a png":   []byte("\x89PN"),
		"half a jpeg":  {0xff, 0xd8},
		"another gif?": []byte("GIF88a"),
	} {
		if got := SniffBlobType(head); got != "" {
			t.Errorf("%s sniffed as %q", name, got)
		}
	}
}

// A project's icon is "" (none) or a key, as the app names its icons, including keys this server has never heard
// of; and nil, not known, is only the same as nil.
//
// ValidIcon: "", "school", "travel", "a", "icon-2", "my_icon" and a key of 32 characters are taken; a key of 33,
// "School", "2fa", "-x", "a b", "a/b", "é" and "school\n" are refused.
// SameIcon: nil and nil are the same, nil and "" are not, "" and "" are, "a" and "b" are not.
func TestProjectIcons(t *testing.T) {
	for _, icon := range []string{"", "school", "travel", "a", "icon-2", "my_icon", "a" + strings.Repeat("b", 31)} {
		if !ValidIcon(icon) {
			t.Errorf("%q refused", icon)
		}
	}
	for _, icon := range []string{"a" + strings.Repeat("b", 32), "School", "2fa", "-x", "a b", "a/b", "é", "school\n"} {
		if ValidIcon(icon) {
			t.Errorf("%q accepted", icon)
		}
	}
	none, a, b := "", "a", "b"
	other := "a"
	for _, c := range []struct {
		x, y *string
		same bool
	}{{nil, nil, true}, {nil, &none, false}, {&none, nil, false}, {&none, &none, true}, {&a, &other, true}, {&a, &b, false}} {
		if got := SameIcon(c.x, c.y); got != c.same {
			t.Errorf("SameIcon(%v, %v) = %v", c.x, c.y, got)
		}
	}
}
