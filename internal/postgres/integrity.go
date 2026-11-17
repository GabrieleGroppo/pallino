package postgres

import (
	"context"
	"database/sql"
	"sort"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The server keeps links whole (docs/API.md, "Integrità").
//
// A link is a project_id, a note_id or a parent_id. They are not foreign keys with SET NULL: that would change a
// row without giving it a revision, and the other devices would never know. Every function here changes rows with
// a new revision and WITHOUT changing their updated_at: the server repaired the record, nobody edited it, and the
// repair must not win or lose a later conflict by its time. updated_by is left as it was too.
//
// A client applies the same rules on its side and sends the rows that come out changed; the server does it again
// because another device, offline, may have linked something to what is gone in the meantime.
//
// What ends a target does not clear the links to it by itself: endProject (sync_projects.go), deleteNote and
// deleteTask touch the target's space, and settleLinks, at the end of the request, clears project_id, note_id and
// parent_id there on the final state. So a task deleted in the same request as its note is deleted from the
// revision its device had, not repaired first with a new one that would make its deletion stale.

// moveProject takes the notes and tasks of a project along when the project changes space: their space_id
// becomes the project's, with the project's new revision. The notes that moved take a new text_revision with it
// (writeNote, step 7) and are added to st.moved; notes and tasks leave their trace in the space they left; both
// spaces are touched. What they in turn point at is left to settleLinks.
func moveProject(ctx context.Context, tx *sql.Tx, st *syncState, projectID, toSpace string, revision int64) error {
	type move struct {
		kind     cloud.Kind
		id, from string
	}
	var moves []move
	for _, q := range []struct {
		kind  cloud.Kind
		query string
	}{
		{cloud.KindNote, `WITH moving AS (SELECT id,space_id FROM notes WHERE project_id=$1 AND space_id<>$2 FOR UPDATE)
UPDATE notes n SET space_id=$2,revision=$3,text_revision=$3 FROM moving WHERE n.id=moving.id RETURNING n.id::text,moving.space_id::text`},
		{cloud.KindTask, `WITH moving AS (SELECT id,space_id FROM tasks WHERE project_id=$1 AND space_id<>$2 FOR UPDATE)
UPDATE tasks k SET space_id=$2,revision=$3 FROM moving WHERE k.id=moving.id RETURNING k.id::text,moving.space_id::text`},
	} {
		rows, err := tx.QueryContext(ctx, q.query, projectID, toSpace, revision)
		if err != nil {
			return err
		}
		for rows.Next() {
			m := move{kind: q.kind}
			if err = rows.Scan(&m.id, &m.from); err != nil {
				rows.Close()
				return err
			}
			moves = append(moves, m)
		}
		err = rows.Err()
		rows.Close()
		if err != nil {
			return err
		}
	}
	for _, m := range moves {
		if err := leaveTrace(ctx, tx, m.kind, m.id, m.from, toSpace, st.now, revision); err != nil {
			return err
		}
		if err := st.touch(ctx, tx, m.from, revision); err != nil {
			return err
		}
		if m.kind == cloud.KindNote {
			st.moved = append(st.moved, m.id)
		}
	}
	if len(moves) > 0 {
		return st.touch(ctx, tx, toSpace, revision)
	}
	return nil
}

// leaveTrace records that a record left a space without being deleted: a tombstone of (kind, id) in the space it
// left, with the given revision and instant. Who is only in that space loses the record; who is also in the space
// it went to never receives this tombstone (pull.go hides the tombstone of what the caller can see alive). The
// tombstone of the same record in the space it arrives in, if it had left it before, is removed.
func leaveTrace(ctx context.Context, tx *sql.Tx, kind cloud.Kind, id, fromSpace, toSpace string, at time.Time, revision int64) error {
	if _, err := tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,space_id,deleted_at,revision) VALUES($1,$2,$3,$4,$5)
ON CONFLICT (kind,id,space_id) WHERE space_id IS NOT NULL DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, string(kind), id, fromSpace, at, revision); err != nil {
		return err
	}
	_, err := tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind=$1 AND id=$2 AND space_id=$3`, string(kind), id, toSpace)
	return err
}

// endSpaceContent writes the tombstones of everything in a space that is about to be deleted, before the cascade
// removes the rows: projects, notes and tasks, each in that space, at the space's deletion time
// (nil: the database's now) and with the deletion's revision. What the same request moved elsewhere is no longer
// in the space and is not touched. deleteSpace (spaces.go) calls it.
func endSpaceContent(ctx context.Context, tx *sql.Tx, spaceID string, at *time.Time, revision int64) error {
	for _, table := range []struct{ kind, name string }{{"project", "projects"}, {"note", "notes"}, {"task", "tasks"}} {
		if _, err := tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,space_id,deleted_at,revision) SELECT $4,id,space_id,coalesce($2::timestamptz,now()),$3 FROM `+table.name+` WHERE space_id=$1
ON CONFLICT (kind,id,space_id) WHERE space_id IS NOT NULL DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, spaceID, at, revision, table.kind); err != nil {
			return err
		}
	}
	return nil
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
// read their outcomes again. The repairs of one request share one revision.
func settleLinks(ctx context.Context, tx *sql.Tx, st *syncState) (changed map[cloud.Kind][]string, err error) {
	spaces := make([]string, 0, len(st.spaces))
	for space := range st.spaces {
		spaces = append(spaces, space)
	}
	sort.Strings(spaces)
	// What is broken, read for every space before anything is cleared.
	type broken struct {
		kind                  cloud.Kind
		id, space             string
		project, note, parent bool
	}
	var repairs []broken
	for _, space := range spaces {
		rows, err := tx.QueryContext(ctx, `SELECT 'note',n.id::text,true,false,false FROM notes n WHERE n.space_id=$1 AND n.project_id IS NOT NULL
AND NOT EXISTS(SELECT 1 FROM projects p WHERE p.id=n.project_id AND p.space_id=n.space_id)
UNION ALL
SELECT 'task',id,project,note,parent FROM (SELECT k.id::text AS id,
 k.project_id IS NOT NULL AND NOT EXISTS(SELECT 1 FROM projects p WHERE p.id=k.project_id AND p.space_id=k.space_id) AS project,
 k.note_id IS NOT NULL AND NOT EXISTS(SELECT 1 FROM notes n WHERE n.id=k.note_id AND n.space_id=k.space_id) AS note,
 k.parent_id IS NOT NULL AND (k.parent_id=k.id OR NOT EXISTS(SELECT 1 FROM tasks p WHERE p.id=k.parent_id AND p.space_id=k.space_id AND p.parent_id IS NULL)) AS parent
 FROM tasks k WHERE k.space_id=$1) t WHERE project OR note OR parent
ORDER BY 1,2`, space)
		if err != nil {
			return nil, err
		}
		for rows.Next() {
			b := broken{space: space}
			if err = rows.Scan(&b.kind, &b.id, &b.project, &b.note, &b.parent); err != nil {
				rows.Close()
				return nil, err
			}
			repairs = append(repairs, b)
		}
		err = rows.Err()
		rows.Close()
		if err != nil {
			return nil, err
		}
	}
	changed = map[cloud.Kind][]string{}
	if len(repairs) == 0 {
		return changed, nil
	}
	rev, err := st.w.next(ctx, tx)
	if err != nil {
		return nil, err
	}
	touched := map[string]bool{}
	for _, b := range repairs {
		if b.kind == cloud.KindNote {
			_, err = tx.ExecContext(ctx, `UPDATE notes SET project_id=NULL,revision=$2 WHERE id=$1`, b.id, rev)
		} else {
			_, err = tx.ExecContext(ctx, `UPDATE tasks SET project_id=CASE WHEN $3 THEN NULL ELSE project_id END,note_id=CASE WHEN $4 THEN NULL ELSE note_id END,
parent_id=CASE WHEN $5 THEN NULL ELSE parent_id END,revision=$2 WHERE id=$1`, b.id, rev, b.project, b.note, b.parent)
		}
		if err != nil {
			return nil, err
		}
		changed[b.kind] = append(changed[b.kind], b.id)
		if !touched[b.space] {
			touched[b.space] = true
			if err = st.w.touchSpace(ctx, tx, b.space, rev); err != nil {
				return nil, err
			}
		}
	}
	return changed, nil
}

// copyBlobRefs makes the space a note arrived in hold the images the note's text declares and the space it left
// holds: the file is the same one, and no client uploads anything again. It skips what would not fit the
// destination's quota: those images then read as missing, like any other. Phase 5, migration 013.
func copyBlobRefs(ctx context.Context, tx *sql.Tx, noteIDs []string) error {
	return cloud.ErrNotImplemented
}
