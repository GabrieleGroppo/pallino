package httpapi_test

import "testing"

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
func TestNoteGoesUpAndComesDown(t *testing.T) { phase(t, 3) }

// The server keeps `data` without reading it.
//
// Four notes whose data has type "list", "bookmark", "template" and "note", each with fields the server has never
// heard of (nested objects, arrays, numbers, null), and no "schema" in one of them.
//   - All are "settled", and come back with data equal as JSON (sameJSON): no key added, dropped or changed.
//   - A list's body ("- [ ] milk") and a bookmark's body (link, description, image) come back byte for byte.
func TestNoteDataIsKeptAsItIs(t *testing.T) { phase(t, 3) }

// Sending the same note again costs nothing.
//
// The same request twice.
//   - The second answer's outcome carries the same revision and text_revision; the account's head did not move;
//     the note has no versions.
//   - The same with only the header (no text) the second time.
func TestSendingANoteAgainChangesNothing(t *testing.T) { phase(t, 3) }

// Header and text are decided apart.
//
// A note at revision r. Device A sends a new text from base r (accepted: revision r2, text_revision r2). Device B,
// which has not seen that, pins the note: header only, base r, a later updated_at.
//   - B's header is accepted (its base is stale, its time is later), and the text is A's: the outcome has no text
//     and no saved_version.
//   - A third device pulling from r2 receives the note WITHOUT text: the text did not change after r2.
//   - A header sent with an older updated_at and the stale base loses: the outcome carries the server's data.
func TestNoteHeaderAndTextAreDecidedApart(t *testing.T) { phase(t, 3) }

// The one conflict rule, on a note's header (the same table as for projects: TestContentSyncRevisionsOutcomesAndRestore).
//
//   - base = the note's revision, a time OLDER than the stored one: accepted (a causal edit beats the clocks).
//   - a stale base and a later time: accepted. A stale base and the same time, or an earlier one: the server's stays.
//   - a stale base and a time in the future: the server's stays.
//   - base = the note's revision and a time in the future: accepted, saved with the server's clock, not the future.
func TestNoteHeaderLatestChangeWins(t *testing.T) { phase(t, 3) }

// A note's text travels only when it is new for who receives it.
//
// A note of 200 KB of body.
//   - After a change of header only, a device pulling from before that change receives the note without `text`
//     and with the text_revision it already has.
//   - After a change of text, it receives `text`.
//   - A device from since 0 always receives `text`.
func TestNoteTextTravelsOnlyWhenNew(t *testing.T) { phase(t, 3) }

// A note can't begin, or come back, without its text.
//
//   - A note the server never saw, sent without `text`: "text_required", no record, nothing saved.
//   - A note that was deleted, sent again from its tombstone's revision without `text`: "text_required".
//   - The same with `text`: "settled", the note is back, alive, with a new revision.
//   - A header-only write to a note that is alive is fine.
func TestNoteNeedsItsTextToExist(t *testing.T) { phase(t, 3) }

// A note that is unusable on its own gets "invalid", and the others of the request go on.
//
// One request with a good note and, one at a time, a note with: a zero updated_at; a negative base_revision; data
// that is an array, a string, or missing; data longer than Limits.NoteDataBytes; a text with a zero updated_at;
// a title of Limits.NoteTitleChars + 1 characters, or with a line break; title + body past Limits.NoteTextBytes;
// more blobs than Limits.NoteBlobs; a blob whose file is not "<64 hex>.<ext>"; the same blob twice.
//   - The bad one's outcome is "invalid" with reason "updated_at", "base_revision", "data", "data",
//     "text.updated_at", "title", "body", "blobs" … as cloud.NoteFault says, and no record; the good one is "settled".
//   - A title of exactly the limit, an empty title, an empty body: fine.
//   - These fail the WHOLE request with 400 invalid_input, and nothing is saved: an id or space_id or project_id
//     that is not a UUID; the same note ID twice; a note ID that is also in `deleted` with kind "note".
//   - Uppercase UUIDs are accepted and answered in lowercase.
func TestAnInvalidNoteDoesNotStopTheOthers(t *testing.T) { phase(t, 3) }

// An ID that belongs to something the caller can't see is taken, and says nothing more.
//
// X has a note N in a space of its own. Y, who shares nothing with X, sends a note with N's ID into its own space.
//   - Y's outcome is "id_taken", with no note, no deleted, no reason. X's note is untouched, and X's head did not
//     move.
//   - Y deleting N: "id_taken". Y sending N again after X deleted it: still "id_taken" (the tombstone is X's).
//   - Y gives its note a new ID and sends it: "settled".
func TestNoteIDOfSomebodyElseIsTaken(t *testing.T) { phase(t, 3) }

// A creation never moves a note; a change made from it does.
//
// One account in two spaces, A and B, with a note N in A.
//   - N sent with base_revision 0 and space B (what a second copy of the demo, or of a backup, would send):
//     "id_taken"; N is still in A.
//   - N sent with base = its revision and space B: "settled", and N is in B.
//   - N sent with base_revision 0 and space A, an older time: "settled" with the server's note (the same space
//     merges by ID, and the older copy loses).
func TestACreationNeverMovesANote(t *testing.T) { phase(t, 3) }

// A note that changes space is a deletion for who can't follow it, and only for them.
//
// Spaces A and B. P is in both; Q is only in A. P moves note N from A to B.
//   - Q's round has N in `deleted`: kind "note", space_id A. Q's notes do not have it.
//   - P's other device receives N with space_id B and does NOT receive that deletion.
//   - P moves N back to A: Q receives N again, WITH its text though the text never changed (a note that changes
//     space takes a new text_revision), and no deletion of it.
//   - N's versions are still there after both moves.
func TestNoteMovingBetweenSpaces(t *testing.T) { phase(t, 3) }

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
func TestNoteDeletion(t *testing.T) { phase(t, 3) }

// A note leaves its project when the project is not there for it.
//
//   - A note sent with a project of ANOTHER space, or a project that does not exist: "settled", saved with
//     project_id null, and the outcome shows null.
//   - Its project is deleted: the note stays in the space with project_id null, a NEW revision, and the SAME
//     updated_at and updated_by; another device receives it.
//   - A note and its new project in the same request: the link is kept.
func TestNoteLeavesAProjectThatIsNotThere(t *testing.T) { phase(t, 3) }

// A project that changes space takes its notes along.
//
// A project with two notes in space A is moved to space B (same account).
//   - Both notes are now in B, with new revisions and their updated_at unchanged; they keep the project.
//   - A note of A that was not in the project stays in A.
func TestProjectMovingTakesItsNotes(t *testing.T) { phase(t, 3) }

// A space that is deleted takes its notes, except what the same request moved out.
//
// A space with notes N1 and N2. One request moves N2 to another space and deletes the space.
//   - N1 is in `deleted` (kind "note", space_id the deleted space); N2 is alive in the other space.
//   - Sending N1 again later, into another space: "id_taken" (its tombstone belongs to a space that is gone); with
//     a new ID it is "settled".
func TestDeletedSpaceTakesItsNotes(t *testing.T) { phase(t, 3) }

// Notes are of the space: every member reads and writes them.
//
// A shared space where the owner wrote a note.
//   - The member, from since 0 after joining, receives it with its text; updated_by is the owner's membership.
//   - The member changes the text from the text_revision it received: accepted; the owner receives the text with
//     text.updated_by = the member's membership, while the note's updated_by (header) is still the owner's.
//   - The member leaves: the note stays, and both updated_by that named the member are now null.
//   - An outsider writing the note's ID gets "id_taken"; writing into the space, "invalid_space".
func TestNotesBelongToTheSpace(t *testing.T) { phase(t, 3) }

// A page is cut by bytes as well as by records, and always moves on.
//
// Limits.PageBytes = 64 KiB, PageRecords = 500. Five notes of 40 KiB each and one of 200 KiB.
//   - No page holds more than one of the 40 KiB notes plus what fits; the 200 KiB note arrives alone in its page:
//     a page always holds at least one record.
//   - The whole round delivers all six, once each.
func TestPagesAreCutByBytes(t *testing.T) { phase(t, 3) }

// A round sends what a record refers to before the record.
//
// PageRecords = 1. A project and a note in it; the project is renamed after the note's last change, so the
// project's revision is the higher of the two.
//   - The round delivers the project in a page before the note's page, though the project's revision is higher.
//   - With phase 4 the same holds for a note before its task and a task before its subtask: TestRoundSendsParentsFirst.
func TestRoundSendsProjectsBeforeNotes(t *testing.T) { phase(t, 3) }
