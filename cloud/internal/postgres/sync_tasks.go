package postgres

import (
	"context"
	"database/sql"
	"errors"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// Tasks in a synchronization (docs/API.md, "Task"). Migration 012.

// writeTask applies one task of a request and returns its outcome: writeNote without the text.
//
//  1. cloud.TaskFault, or data PostgreSQL can't keep (dataFault) → "invalid".
//  2. Not a member of t.SpaceID → "invalid_space".
//  3. taskAt(t.ID): hidden → "id_taken"; alive in another space of the caller with base 0 → "id_taken".
//  4. cloud.Decide(t.BaseRevision, t.UpdatedAt, stored, now) on the whole record: space, project, note, parent,
//     data and updated_at together, where stored is the task's revision and updated_at, or its tombstone's
//     revision and deleted_at, or zero. There are no parts: who completes a task on one device and renames it on
//     another keeps the later of the two changes, whole. A task that is not alive comes back only when it wins:
//     otherwise the outcome carries its tombstone.
//  5. Nothing changed (the same record again) → no revision. Otherwise one revision, the tombstone of the ID in
//     the task's space removed, a trace in the space it left, both spaces touched.
//  6. "settled", with the task as it now is.
//
// A task moved out of a space the same request deletes leaves it even when its change lost, as it is now, like a
// note.
//
// The three links are saved as sent and checked by settleLinks at the end of the request, on the state the whole
// request leaves: a task can arrive before the note or the parent it refers to when they are in the same request,
// and the request sends parents before subtasks anyway (sync.go).
func writeTask(ctx context.Context, tx *sql.Tx, st *syncState, t cloud.TaskState) (cloud.SyncOutcome, error) {
	out := cloud.SyncOutcome{Kind: cloud.KindTask, ID: t.ID, Code: cloud.OutcomeSettled}
	fault, err := dataFault(ctx, tx, cloud.TaskFault(t, st.limits), t.Data)
	if err != nil {
		return out, err
	}
	if fault != "" {
		out.Code, out.Reason = cloud.OutcomeInvalid, fault
		return out, nil
	}
	kind, role, _, err := spaceKindOf(ctx, tx, st.user, t.SpaceID)
	if err != nil {
		return out, err
	}
	if kind != liveSpace || !cloud.Can(role, cloud.ActContent) {
		out.Code = cloud.OutcomeInvalidSpace
		return out, nil
	}
	look, err := taskAt(ctx, tx, st.user, t.ID, true)
	if err != nil {
		return out, err
	}
	cur := look.task
	if look.hidden || (cur != nil && cur.SpaceID != t.SpaceID && t.BaseRevision == 0) {
		out.Code = cloud.OutcomeIDTaken
		return out, nil
	}
	var stored cloud.Stored
	if cur != nil {
		stored = cloud.Stored{Revision: cur.Revision, At: cur.UpdatedAt}
	} else if look.gone != nil {
		stored = cloud.Stored{Revision: look.gone.Revision, At: look.gone.DeletedAt}
	}
	accept, at := cloud.Decide(t.BaseRevision, t.UpdatedAt, stored, st.now)
	switch {
	case cur == nil && !accept:
		out.Deleted = look.gone
		return out, nil
	case cur == nil:
		rev, err := st.w.next(ctx, tx)
		if err != nil {
			return out, err
		}
		if _, err = tx.ExecContext(ctx, `INSERT INTO tasks(id,space_id,project_id,note_id,parent_id,updated_at,revision,updated_by,data)
VALUES($1,$2,nullif($3,'')::uuid,nullif($4,'')::uuid,nullif($5,'')::uuid,$6,$7,$8,$9::jsonb)`,
			t.ID, t.SpaceID, t.ProjectID, t.NoteID, t.ParentID, at, rev, st.user, string(t.Data)); err != nil {
			return out, err
		}
		if err = st.arrived(ctx, tx, cloud.KindTask, t.ID, "", t.SpaceID, rev); err != nil {
			return out, err
		}
	case accept:
		var same bool
		if err = tx.QueryRowContext(ctx, `SELECT data=$2::jsonb FROM tasks WHERE id=$1`, t.ID, string(t.Data)).Scan(&same); err != nil {
			return out, err
		}
		if same && t.SpaceID == cur.SpaceID && t.ProjectID == cur.ProjectID && t.NoteID == cur.NoteID && t.ParentID == cur.ParentID {
			out.Task = cur
			return out, nil
		}
		rev, err := st.w.next(ctx, tx)
		if err != nil {
			return out, err
		}
		if _, err = tx.ExecContext(ctx, `UPDATE tasks SET space_id=$2,project_id=nullif($3,'')::uuid,note_id=nullif($4,'')::uuid,parent_id=nullif($5,'')::uuid,
updated_at=$6,revision=$7,updated_by=$8,data=$9::jsonb WHERE id=$1`,
			t.ID, t.SpaceID, t.ProjectID, t.NoteID, t.ParentID, at, rev, st.user, string(t.Data)); err != nil {
			return out, err
		}
		if err = st.arrived(ctx, tx, cloud.KindTask, t.ID, cur.SpaceID, t.SpaceID, rev); err != nil {
			return out, err
		}
	case t.SpaceID != cur.SpaceID && st.deletingSpaces[cur.SpaceID]:
		// The change lost, the move doesn't: it goes as it is now.
		rev, err := st.w.next(ctx, tx)
		if err != nil {
			return out, err
		}
		if _, err = tx.ExecContext(ctx, `UPDATE tasks SET space_id=$2,revision=$3 WHERE id=$1`, t.ID, t.SpaceID, rev); err != nil {
			return out, err
		}
		if err = st.arrived(ctx, tx, cloud.KindTask, t.ID, cur.SpaceID, t.SpaceID, rev); err != nil {
			return out, err
		}
	default:
		out.Task = cur
		return out, nil
	}
	now, err := taskAt(ctx, tx, st.user, t.ID, false)
	out.Task = now.task
	return out, err
}

// arrived is what follows a record written in a space with revision: its tombstone in that space, if it had one,
// goes; a record that came from another space (from not empty and not space) leaves its trace there and is
// touched there too; the space it is in is touched.
func (st *syncState) arrived(ctx context.Context, tx *sql.Tx, kind cloud.Kind, id, from, space string, revision int64) error {
	if from != "" && from != space {
		if err := leaveTrace(ctx, tx, kind, id, from, space, st.now, revision); err != nil {
			return err
		}
		if err := st.touch(ctx, tx, from, revision); err != nil {
			return err
		}
	} else if _, err := tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind=$1 AND id=$2 AND space_id=$3`, string(kind), id, space); err != nil {
		return err
	}
	return st.touch(ctx, tx, space, revision)
}

// deleteTask applies one deletion of a task, as deleteNote does for a note: "invalid" for a zero deleted_at or a
// negative base, "id_taken" when the caller can't see it, then cloud.Decide against the task's revision and
// updated_at. Accepted: the task goes, its tombstone stays in its space with one revision, and the space is
// touched, so that settleLinks clears the parent of its subtasks, which stay. A task already deleted answers its
// tombstone; one the server never saw answers nothing and leaves no tombstone.
func deleteTask(ctx context.Context, tx *sql.Tx, st *syncState, d cloud.Deletion) (cloud.SyncOutcome, error) {
	out := cloud.SyncOutcome{Kind: cloud.KindTask, ID: d.ID, Code: cloud.OutcomeSettled}
	if fault := deletionFault(d); fault != "" {
		out.Code, out.Reason = cloud.OutcomeInvalid, fault
		return out, nil
	}
	look, err := taskAt(ctx, tx, st.user, d.ID, true)
	if err != nil {
		return out, err
	}
	if look.hidden {
		out.Code = cloud.OutcomeIDTaken
		return out, nil
	}
	cur := look.task
	if cur == nil {
		out.Deleted = look.gone
		return out, nil
	}
	accept, at := cloud.Decide(d.BaseRevision, d.DeletedAt, cloud.Stored{Revision: cur.Revision, At: cur.UpdatedAt}, st.now)
	if !accept {
		out.Task = cur
		return out, nil
	}
	rev, err := st.w.next(ctx, tx)
	if err != nil {
		return out, err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM tasks WHERE id=$1`, d.ID); err != nil {
		return out, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,space_id,deleted_at,revision) VALUES('task',$1,$2,$3,$4)
ON CONFLICT (kind,id,space_id) WHERE space_id IS NOT NULL DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, d.ID, cur.SpaceID, at, rev); err != nil {
		return out, err
	}
	if err = st.touch(ctx, tx, cur.SpaceID, rev); err != nil {
		return out, err
	}
	out.Deleted = &cloud.ContentDeletion{Kind: cloud.KindTask, ID: d.ID, SpaceID: cur.SpaceID, DeletedAt: at, Revision: rev}
	return out, nil
}

// taskLook is what the server knows about a task ID, for one caller: see noteLook.
type taskLook struct {
	task   *cloud.Task
	gone   *cloud.ContentDeletion
	hidden bool
}

// The columns of a task, with updated_by as a membership of the task's space.
const taskColumns = `k.id::text,k.space_id::text,coalesce(k.project_id::text,''),coalesce(k.note_id::text,''),coalesce(k.parent_id::text,''),
k.updated_at,k.revision,coalesce(um.id::text,''),k.data::text`

const taskJoins = `tasks k LEFT JOIN space_memberships um ON um.space_id=k.space_id AND um.user_id=k.updated_by`

func scanTask(row scanner, extra ...any) (*cloud.Task, error) {
	t := &cloud.Task{}
	var data string
	if err := row.Scan(append([]any{&t.ID, &t.SpaceID, &t.ProjectID, &t.NoteID, &t.ParentID, &t.UpdatedAt, &t.Revision, &t.UpdatedBy, &data}, extra...)...); err != nil {
		return nil, err
	}
	t.Data, t.UpdatedAt = []byte(data), t.UpdatedAt.UTC()
	return t, nil
}

// taskAt looks a task ID up for user, as noteAt does a note: alive first, then its tombstones; strict for a write.
func taskAt(ctx context.Context, tx *sql.Tx, user, id string, strict bool) (taskLook, error) {
	var member bool
	t, err := scanTask(tx.QueryRowContext(ctx, `SELECT `+taskColumns+`,EXISTS(SELECT 1 FROM space_memberships m WHERE m.space_id=k.space_id AND m.user_id=$1) FROM `+taskJoins+` WHERE k.id=$2`, user, id), &member)
	if err == nil {
		if !member {
			return taskLook{hidden: true}, nil
		}
		return taskLook{task: t}, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return taskLook{}, err
	}
	gone, hidden, err := tombstoneAt(ctx, tx, cloud.KindTask, user, id, strict)
	return taskLook{gone: gone, hidden: hidden}, err
}

// dataFault adds to the fault cloud.NoteFault or cloud.TaskFault found what only PostgreSQL knows: whether it can
// keep data as jsonb. A \u0000, an unpaired surrogate or a number past its numeric type are valid JSON that jsonb
// refuses; without this, one such record would fail its whole request, at every retry. The order of the reasons
// stays the one of cloud: "data" comes after "updated_at" and "base_revision" and before the others.
func dataFault(ctx context.Context, tx *sql.Tx, fault string, data []byte) (string, error) {
	switch fault {
	case "updated_at", "base_revision", "data":
		return fault, nil
	}
	var ok bool
	if err := tx.QueryRowContext(ctx, `SELECT pg_input_is_valid($1,'jsonb')`, string(data)).Scan(&ok); err != nil {
		return "", err
	}
	if !ok {
		return "data", nil
	}
	return fault, nil
}
