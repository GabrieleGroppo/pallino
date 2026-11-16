package cloud

import "testing"

// The rules of the domain that need no database. They run without PostgreSQL, in milliseconds: every case of a
// rule belongs here, and the tests of internal/httpapi only prove that the rule is the one applied.

// phase skips a test of the skeleton until its phase of docs/IMPLEMENTING.md is written.
func phase(t *testing.T, n int) {
	t.Helper()
	t.Skipf("phase %d of docs/IMPLEMENTING.md is not implemented", n)
}

// The permission table, row by row.
func TestCan(t *testing.T) {
	all := []Action{ActContent, ActSeeMembers, ActSpaceMeta, ActInvite, ActRemoveMember, ActDeleteSpace, ActLeave, ActRenameSelf}
	allowed := map[string]map[Action]bool{
		RoleOwner:  {ActContent: true, ActSeeMembers: true, ActSpaceMeta: true, ActInvite: true, ActRemoveMember: true, ActDeleteSpace: true, ActRenameSelf: true},
		RoleMember: {ActContent: true, ActSeeMembers: true, ActLeave: true, ActRenameSelf: true},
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

// The limits a client is told are the ones of docs/API.md.
func TestDefaultLimits(t *testing.T) {
	l := DefaultLimits
	if l.BodyBytes != 4<<20 || l.Writes != 200 || l.PageRecords != 500 || l.PageBytes != 2<<20 ||
		l.NoteTitleChars != 500 || l.NoteTextBytes != 1<<20 || l.NoteDataBytes != 4<<10 || l.TaskDataBytes != 16<<10 ||
		l.NoteBlobs != 100 || l.BlobBytes != 10<<20 || l.SpaceBlobBytes != 1<<30 ||
		l.SpaceMembers != 50 || l.SpaceInvitations != 20 || l.NoteVersions != 50 {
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
func TestDecide(t *testing.T) { phase(t, 1) }

// NoteFault: one note per reason, in the order of the comment of NoteFault, and a note with two faults answers
// the first. Fine: an empty title, an empty body, a title of exactly the limit, no text, data `{}`, a body with
// "\r\n" (the server does not rewrite line ends). Faults: data `[]`, `"x"`, `null`, empty, two JSON values, an
// object one byte past the limit; a title with "\n", "\r" or NUL, or invalid UTF-8; title+body one byte past the
// limit; a blob file in uppercase hex, with an extension not in BlobTypes, listed twice; negative w, h or bytes.
func TestNoteFault(t *testing.T) { phase(t, 3) }

// TextHash: equal for equal title and body; different when a character moves from the end of the title to the
// start of the body ("ab","c" against "a","bc"); different for an empty title against an empty body with the same
// text; it does not change with BlobRefs (they are not part of it).
func TestTextHash(t *testing.T) { phase(t, 3) }

// TaskFault: one task per reason, in the order of its comment. Fine: no links, data `{}`, a parent that is
// another task.
func TestTaskFault(t *testing.T) { phase(t, 4) }

// Page: ParsePage(p.String()) gives p back for every stage, with revision 0 and a large one, with an empty key and
// a key of kind+ID+space; the string is base64url without padding and at most 512 characters. ParsePage refuses
// with ErrInvalid: "", "!!", valid base64 of "{}", an unknown stage, a negative until or revision, 513 characters.
func TestPage(t *testing.T) { phase(t, 1) }

// ValidBlobFile: "<64 lowercase hex>.webp|png|jpg|jpeg|gif" gives the hash; refused: uppercase hex, 63 or 65
// characters, no extension, another extension, a path ("a/b.png"), an empty string.
// SniffBlobType: the first bytes of a WebP ("RIFF....WEBP"), a PNG, a JPEG and a GIF (87a and 89a) give their
// type; an empty slice, text, an SVG, a RIFF that is a WAV give "".
func TestBlobNamesAndTypes(t *testing.T) { phase(t, 5) }
