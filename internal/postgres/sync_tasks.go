package postgres

import (
	"context"
	"database/sql"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Tasks in a synchronization (docs/API.md, "Task"). Phase 4, migration 012.

// writeTask applies one task of a request and returns its outcome: writeNote without the text.
//
//  1. cloud.TaskFault → "invalid".
//  2. Not a member of t.SpaceID → "invalid_space".
//  3. taskAt(t.ID): hidden → "id_taken"; alive in another space of the caller with base 0 → "id_taken".
//  4. cloud.Decide(t.BaseRevision, t.UpdatedAt, stored, now) on the whole record: space, project, note, parent,
//     data and updated_at together. There are no parts: who completes a task on one device and renames it on
//     another keeps the later of the two changes, whole.
//  5. Nothing changed (the same record again) → no revision. Otherwise one revision, the tombstone of the ID in
//     the task's space removed, a trace in the space it left, both spaces touched.
//  6. "settled", with the task as it now is.
//
// The three links are saved as sent and checked by settleLinks at the end of the request, on the state the whole
// request leaves: a task can arrive before the note or the parent it refers to when they are in the same request,
// and the request sends parents before subtasks anyway (sync.go).
func writeTask(ctx context.Context, tx *sql.Tx, st *syncState, t cloud.TaskState) (cloud.SyncOutcome, error) {
	return cloud.SyncOutcome{}, cloud.ErrNotImplemented
}

// deleteTask applies one deletion of a task, as deleteNote does for a note. Accepted: the task goes, its
// tombstone stays, and endTask clears the parent of its subtasks, which stay.
func deleteTask(ctx context.Context, tx *sql.Tx, st *syncState, d cloud.Deletion) (cloud.SyncOutcome, error) {
	return cloud.SyncOutcome{}, cloud.ErrNotImplemented
}

// taskLook is what the server knows about a task ID, for one caller: see noteLook.
type taskLook struct {
	task   *cloud.Task
	gone   *cloud.ContentDeletion
	hidden bool
}

func taskAt(ctx context.Context, tx *sql.Tx, user, id string) (taskLook, error) {
	return taskLook{}, cloud.ErrNotImplemented
}
