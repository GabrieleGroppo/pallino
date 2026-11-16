package httpapi_test

import "testing"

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
func TestReplacedTextBecomesAVersion(t *testing.T) { phase(t, 3) }

// A text that arrives too late is kept too, and its author is told where.
//
// The owner and the member both hold T1. The owner writes T2 at 10:00 from T1. The member, who has not seen T2,
// sends T3 written at 09:00, from T1.
//   - The member's outcome is "settled"; its note carries `text` = T2 (the server's, for the member to take) and
//     the same text_revision as after the owner's write; saved_version is the ID of a version.
//   - That version is T3, reason "lost", author the member, text_updated_at 09:00.
//   - The note's text is still T2, and its revision did not move: a lost text changes nothing others must pull.
//   - The versions are two: T3 (lost) and T1 (overwritten by T2), newest saved first.
func TestTextThatLosesBecomesAVersion(t *testing.T) { phase(t, 3) }

// Without a common base, the later text wins, and the earlier is kept.
//
// As above, but the member's T3 was written at 11:00.
//   - The member's outcome has no text and no saved_version: T3 is the note's text.
//   - T2 is a version, reason "overwritten", author the owner.
//   - The owner's next round delivers the note with text T3, text.updated_by the member.
func TestLaterTextWinsAndTheEarlierIsKept(t *testing.T) { phase(t, 3) }

// Who goes on writing does not pile up versions.
//
// One account writes T1, then T2 from T1, then T3 from T2, a few seconds apart.
//   - The note has no versions: each replaced its own author's text, from it, within Limits.VersionWindow.
//   - The note's text_accepted_at is moved 11 minutes back in the database; T4 from T3 keeps T3 as a version.
//   - A text replaced by ANOTHER account is kept whatever the time (TestReplacedTextBecomesAVersion).
//   - A text replaced by the same account with a STALE base (its other device) is kept whatever the time.
func TestWritingOnKeepsNoVersions(t *testing.T) { phase(t, 3) }

// The same text is never kept twice in a row, and a text equal to the note's is not a conflict.
//
//   - The losing request of TestTextThatLosesBecomesAVersion sent again: still two versions, and the outcome
//     carries the same saved_version.
//   - A text equal to the server's (same title and body), with a stale base and any time: no version, no new
//     revision, an outcome without text.
func TestSameTextIsKeptOnce(t *testing.T) { phase(t, 3) }

// A note keeps its last Limits.NoteVersions versions.
//
// Limits.NoteVersions = 3. Two accounts replace each other's text six times.
//   - The note has 3 versions: the three saved last.
func TestVersionsAreCapped(t *testing.T) { phase(t, 3) }

// Reading versions.
//
// A note with three versions by two authors, one of whom then left the space.
//   - GET versions: 200, newest saved first; each has id, title, bytes (of title and body), text_updated_at,
//     saved_at, reason, author {member_id, name}, and NO body.
//   - The author who left has member_id null and the name they had in the space.
//   - GET one version: the same fields and the body.
//   - Limits and types: a list of 50 versions of 1 MiB texts is small, because bodies are not in it.
func TestVersionsAreListedAndRead(t *testing.T) { phase(t, 3) }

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
func TestRestoringAVersion(t *testing.T) { phase(t, 3) }

// Versions are for who can see the note.
//
//   - An outsider listing, reading or restoring: 404 not_found. A member who was removed: 404.
//   - A note that does not exist, a note that was deleted (its versions went with it), a version of another note,
//     an unknown version: 404.
//   - A note or version ID that is not a UUID: 400 invalid_input. No token: 401.
//   - A note moved to another space: its versions are read by the members of the space it is in now, and no
//     longer by who is only in the space it left.
func TestVersionsAreForWhoSeesTheNote(t *testing.T) { phase(t, 3) }
