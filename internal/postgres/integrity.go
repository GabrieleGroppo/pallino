package postgres

import (
	"context"
	"database/sql"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The server keeps links whole (docs/API.md, "Integrità"). Phases 3 and 4.
//
// A link is a project_id, a note_id or a parent_id. They are not foreign keys with SET NULL: that would change a
// row without giving it a revision, and the other devices would never know. Every function here changes rows with
// a new revision and WITHOUT changing their updated_at: the server repaired the record, nobody edited it, and the
// repair must not win or lose a later conflict by its time. updated_by is left as it was too.
//
// A client applies the same rules on its side and sends the rows that come out changed; the server does it again
// because another device, offline, may have linked something to what is gone in the meantime.

// endProject is in sync_projects.go and predates this file; phase 3 makes it clear project_id on the notes and
// tasks of the project it ends, which stay in their space.

// moveProject takes the notes and tasks of a project along when the project changes space: their space_id
// becomes the project's. The notes that moved take a new text_revision with their new revision (writeNote, step
// 7), leave their trace in the space they left, and are added to st.moved. What they in turn point at is left to
// settleLinks.
func moveProject(ctx context.Context, tx *sql.Tx, st *syncState, projectID, toSpace string) error {
	return cloud.ErrNotImplemented
}

// endNote clears note_id on the tasks of a note that is going. The tasks stay.
func endNote(ctx context.Context, tx *sql.Tx, st *syncState, noteID string) error {
	return cloud.ErrNotImplemented
}

// endTask clears parent_id on the subtasks of a task that is going. The subtasks stay as they are.
func endTask(ctx context.Context, tx *sql.Tx, st *syncState, taskID string) error {
	return cloud.ErrNotImplemented
}

// leaveTrace records that a record left a space without being deleted: a tombstone of (kind, id) in the space it
// left, with the given revision and instant. Who is only in that space loses the record; who is also in the space
// it went to never receives this tombstone (pull.go hides the tombstone of what the caller can see alive). The
// tombstone of the same record in the space it arrives in, if it had left it before, is removed.
func leaveTrace(ctx context.Context, tx *sql.Tx, kind cloud.Kind, id, fromSpace, toSpace string, at time.Time, revision int64) error {
	return cloud.ErrNotImplemented
}

// endSpaceContent writes the tombstones of everything in a space that is about to be deleted, before the cascade
// removes the rows: projects, notes and tasks, each in that space, at the space's deletion time. What the same
// request moved elsewhere is no longer in the space and is not touched. It replaces the loop over projects that
// deleteSpace (spaces.go) has today.
func endSpaceContent(ctx context.Context, tx *sql.Tx, st *syncState, spaceID string, at time.Time) error {
	return cloud.ErrNotImplemented
}

// settleLinks runs once, after every write of a request and before the pull is read, and repairs what the
// request left broken, in the spaces it touched. A link is cleared when:
//
//	project_id of a note or task   the project is not alive, or is in another space
//	note_id of a task              the note is not alive, or is in another space
//	parent_id of a task            the parent is not alive, is in another space, is the task itself,
//	                               or has a parent of its own (cloud.MaxTaskLevels)
//
// The last case has one answer whatever the order of the writes: in a chain P ← T ← C the link cleared is the
// deepest, C's. T stays a subtask of P and C becomes a task of its own. Two tasks that are each other's parent
// both lose theirs.
//
// It is evaluated on the state before any clearing, in one pass, and returns the IDs it changed, for sync.go to
// read their outcomes again.
func settleLinks(ctx context.Context, tx *sql.Tx, st *syncState) (changed map[cloud.Kind][]string, err error) {
	return nil, cloud.ErrNotImplemented
}

// copyBlobRefs makes the space a note arrived in hold the images the note's text declares and the space it left
// holds: the file is the same one, and no client uploads anything again. It skips what would not fit the
// destination's quota: those images then read as missing, like any other.
func copyBlobRefs(ctx context.Context, tx *sql.Tx, noteIDs []string) error {
	return cloud.ErrNotImplemented
}
