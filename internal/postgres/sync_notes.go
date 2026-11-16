package postgres

import (
	"context"
	"database/sql"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Notes in a synchronization (docs/API.md, "Note"). Phase 3, migration 011.

// syncState is what the writes of one request share: who writes, the database's clock read once, the limits,
// the write in progress, and what the request is about to delete (a record moved out of a space the same request
// deletes does not go with it).
type syncState struct {
	user   string
	now    time.Time
	limits cloud.Limits
	w      *writing
	// deletingSpaces: the spaces in the request's deleted_spaces.
	deletingSpaces map[string]bool
	// moved: the notes this request moved to another space, for copyBlobRefs.
	moved []string
}

// writeNote applies one note of a request and returns its outcome. In this order, stopping at the first that
// answers:
//
//  1. cloud.NoteFault → "invalid", with the reason, and no record.
//  2. The caller is not a member of n.SpaceID, or the space does not exist → "invalid_space", no record.
//  3. noteAt(n.ID):
//     - alive in a space the caller is not in, or known only by tombstones of spaces the caller is not in →
//     "id_taken", no record: the outcome must not say anything about what the caller can't see;
//     - alive in another space the caller is in, and n.BaseRevision is 0 → "id_taken": a creation never moves
//     an existing record. With a base that is not 0 it is a move, decided at step 5.
//  4. The note is not alive (never seen, or a tombstone the caller can see) and n.Text is nil → "text_required".
//  5. Header: cloud.Decide(n.BaseRevision, n.UpdatedAt, stored header, now), where the stored header is the note's
//     revision and updated_at, or its tombstone's revision and deleted_at, or zero. Accepted: space, project, data
//     and updated_at become the client's, updated_by the caller.
//  6. Text, when n.Text is there: cloud.Decide(Text.BaseRevision, Text.UpdatedAt, stored text, now), where the
//     stored text is text_revision and text_updated_at.
//     - same cloud.TextHash as the stored text → nothing to do: a repeated send;
//     - accepted → keepVersion(overwritten) for the text it replaces, then title, body, hash, blobs,
//     text_updated_at become the client's, text_by the caller, text_accepted_at the database's now;
//     - not accepted → keepVersion(lost) for the client's text; its ID is the outcome's SavedVersion.
//     A note being created takes its text whatever Decide says.
//  7. If steps 5 and 6 changed nothing, no revision is taken: a retry with the same data is free, and so is a
//     text that lost (its version is saved; the note is as it was). Otherwise one revision: `revision` takes it,
//     and `text_revision` too when the text changed OR the note changed space: who is only in the space it
//     arrives in may have dropped it when it left, and needs the text again. The tombstone of the ID in the space
//     the note now is in is removed, a note that changed space leaves a tombstone in the one it left (leaveTrace,
//     integrity.go) and is added to st.moved, and both spaces are touched.
//  8. The outcome is "settled" with the note as it now is. Its Text is set only when the client sent a text and
//     the server's is another one (it lost, at step 6): the client then takes the server's. MissingBlobs lists
//     the images its blobs declare and the space does not hold.
//
// Links are not checked here: a project that is not in the note's space is cleared by settleLinks at the end of
// the request, and the outcome is read again after it.
func writeNote(ctx context.Context, tx *sql.Tx, st *syncState, n cloud.NoteState) (cloud.SyncOutcome, error) {
	return cloud.SyncOutcome{}, cloud.ErrNotImplemented
}

// deleteNote applies one deletion of a note. "invalid" for a zero deleted_at or a negative base; "id_taken" as in
// writeNote when the caller can't see it. Otherwise cloud.Decide(base, deleted_at, stored, now), where the stored
// instant is the later of updated_at and text_updated_at: a deletion older than the last thing written loses.
// Accepted: the note goes (its versions with it, by cascade), its tombstone stays in its space with one revision,
// and endNote clears what pointed at it. The outcome is "settled" with the tombstone, or with the note when the
// deletion lost; a note already deleted answers with its tombstone and takes no revision; a note the server never
// saw answers "settled" with nothing, and no tombstone is written.
func deleteNote(ctx context.Context, tx *sql.Tx, st *syncState, d cloud.Deletion) (cloud.SyncOutcome, error) {
	return cloud.SyncOutcome{}, cloud.ErrNotImplemented
}

// noteLook is what the server knows about a note ID, for one caller.
type noteLook struct {
	note *cloud.Note // alive, with Text when asked for
	gone *cloud.ContentDeletion
	// hidden: the ID is alive in a space the caller is not in, or known only by tombstones of such spaces.
	hidden bool
}

// noteAt looks a note ID up: alive first, then its tombstones. Among several tombstones the caller can see (the
// note moved between their spaces and was then deleted) the one with the highest revision is the note's end.
func noteAt(ctx context.Context, tx *sql.Tx, user, id string, withText bool) (noteLook, error) {
	return noteLook{}, cloud.ErrNotImplemented
}

// keepVersion sets a text aside as a version of its note (docs/API.md, "Versioni") and returns the version's ID,
// or "" when nothing was kept. author is the account that wrote that text, with their name in the note's space
// now.
//
// Nothing is kept when:
//   - reason is overwritten, the same account is replacing its own text from the stored text_revision, and the
//     stored text_accepted_at is less than Limits.VersionWindow ago: it is still writing it;
//   - the text's hash is that of the note's current text, or of its newest version: the same text is never kept
//     twice in a row.
//
// After inserting, the note's versions beyond Limits.NoteVersions are deleted, oldest saved_at first.
func keepVersion(ctx context.Context, tx *sql.Tx, st *syncState, noteID, reason, title, body string, at time.Time, author string) (string, error) {
	return "", cloud.ErrNotImplemented
}

// missingBlobs returns, of the images refs declare, the hashes the space does not hold.
func missingBlobs(ctx context.Context, tx *sql.Tx, spaceID string, refs []cloud.BlobRef) ([]string, error) {
	return nil, cloud.ErrNotImplemented
}
