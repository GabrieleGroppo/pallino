package postgres

import (
	"bytes"
	"context"
	"database/sql"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// What an API key does with the content of the spaces it reaches (httpapi.AgentStore, docs/API.md, "Chiavi API").
//
// A key is its account, narrowed by its grants. Every write goes through the functions of the synchronization
// (writeProject, writeNote, writeTask and the deletions), with base_revision the record's current revision and the
// database's now as its instant: under the shared lock it is causal by construction, as a restored version is.
// So a change made by a key takes revisions, touches every member of the space, keeps versions, leaves tombstones
// and has its links settled exactly as one from a device of the account; the phones receive it at their next
// round, and SSE and FCM wake them.
//
// Every method answers, in this order:
//   - ErrUnauthorized for a key that does not exist, was revoked or has expired (keyAccess);
//   - ErrNotFound for a space the key does not reach, and for a record that does not exist, that the account can't
//     see, or that the key may not read (cloud.KeyAccess.Sees): a key is never told what it can't read;
//   - ErrForbidden for an action its grant does not list in a space it reaches (cloud.KeyAccess.Check);
//   - ErrConflict when the change carries the revision it was made from and the record has another one;
//   - cloud.InvalidField for a value the record can't take.

// keyNote is the note id alive in a space the account is in and the key may read, or ErrNotFound.
func keyNote(ctx context.Context, tx *sql.Tx, k cloud.KeyAccess, id string) (*storedNote, error) {
	n, err := visibleNote(ctx, tx, k.UserID, id)
	if err == nil && !k.Sees(n.SpaceID, cloud.KindNote) {
		err = cloud.ErrNotFound
	}
	return n, err
}

// keyTask is the task id alive in a space the account is in and the key may read, or ErrNotFound.
func keyTask(ctx context.Context, tx *sql.Tx, k cloud.KeyAccess, id string) (*cloud.Task, error) {
	look, err := taskAt(ctx, tx, k.UserID, id, true)
	if err != nil {
		return nil, err
	}
	if look.task == nil || !k.Sees(look.task.SpaceID, cloud.KindTask) {
		return nil, cloud.ErrNotFound
	}
	return look.task, nil
}

// keyProject is the project id alive in a space the account is in and the key may read, or ErrNotFound.
func keyProject(ctx context.Context, tx *sql.Tx, k cloud.KeyAccess, id string) (*cloud.Project, error) {
	p, _, _, err := projectAt(ctx, tx, k.UserID, id, true)
	if err != nil {
		return nil, err
	}
	if p == nil || !k.Sees(p.SpaceID, cloud.KindProject) {
		return nil, cloud.ErrNotFound
	}
	return p, nil
}

// checkAll is Check for every action a change needs.
func checkAll(k cloud.KeyAccess, space string, kind cloud.Kind, actions []cloud.KeyAction) error {
	for _, a := range actions {
		if err := k.Check(space, kind, a); err != nil {
			return err
		}
	}
	return nil
}

// sameRevision: a change that says which revision it was made from (not 0) is refused when the record has another.
func sameRevision(expected, current int64) error {
	if expected != 0 && expected != current {
		return cloud.ErrConflict
	}
	return nil
}

func newID(ctx context.Context, tx *sql.Tx) (string, error) {
	var id string
	err := tx.QueryRowContext(ctx, `SELECT gen_random_uuid()::text`).Scan(&id)
	return id, err
}

// settled is the record of an outcome of the synchronization's writes, for a key: an invalid one is the field at
// fault; anything but settled can't happen to a write a key makes under the lock, from what the server holds, and
// is a failure.
func settled(o cloud.SyncOutcome) error {
	switch o.Code {
	case cloud.OutcomeSettled:
		return nil
	case cloud.OutcomeInvalid:
		return cloud.InvalidField{Field: o.Reason}
	case cloud.OutcomeNameTaken, cloud.OutcomeJoined:
		return cloud.ErrNameTaken
	}
	return fmt.Errorf("unexpected outcome %s for a key's write", o.Code)
}

// linkIn reports whether a live record of table with that ID is in space: what a key may link a record to.
func linkIn(ctx context.Context, tx *sql.Tx, table, id, space string) (bool, error) {
	var ok bool
	err := tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM `+table+` WHERE id=$1 AND space_id=$2)`, id, space).Scan(&ok)
	return ok, err
}

// link is the ID a change leaves in a link: the current one when the change does not set it, "" when it clears it.
func link(o cloud.Opt[string], current string) string {
	switch {
	case !o.Set:
		return current
	case o.Null:
		return ""
	}
	return o.V
}

// ---- reads

// KeySpaces is a read: the spaces the key reaches, as the account sees them (members included), with the grant
// of each, in the order of their IDs.
func (s *Store) KeySpaces(ctx context.Context, key []byte) ([]cloud.ReachedSpace, error) {
	out := []cloud.ReachedSpace{}
	err := s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		spaces, err := spaceList(ctx, tx, k.UserID, "")
		if err != nil {
			return err
		}
		for _, sp := range spaces {
			if reach, ok := k.Spaces[sp.ID]; ok {
				out = append(out, cloud.ReachedSpace{Space: sp, Grant: reach.Grant})
			}
		}
		return nil
	})
	return out, err
}

// KeyProjects is a read: the projects of a space, by name.
func (s *Store) KeyProjects(ctx context.Context, key []byte, space string) ([]cloud.Project, error) {
	out := []cloud.Project{}
	err := s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		if err := k.Check(space, cloud.KindProject, cloud.KeyRead); err != nil {
			return err
		}
		rows, err := tx.QueryContext(ctx, `SELECT id::text,space_id::text,name,icon,updated_at,revision FROM projects WHERE space_id=$1 ORDER BY name_key,id`, space)
		if err != nil {
			return err
		}
		defer rows.Close()
		for rows.Next() {
			var p cloud.Project
			if err = rows.Scan(&p.ID, &p.SpaceID, &p.Name, &p.Icon, &p.UpdatedAt, &p.Revision); err != nil {
				return err
			}
			p.UpdatedAt = p.UpdatedAt.UTC()
			out = append(out, p)
		}
		return rows.Err()
	})
	return out, err
}

// filters builds the WHERE of a listing: the space first, then each condition with its argument.
type filters struct {
	where []string
	args  []any
}

func (f *filters) add(cond string, arg any) {
	f.args = append(f.args, arg)
	f.where = append(f.where, strings.ReplaceAll(cond, "$?", fmt.Sprintf("$%d", len(f.args))))
}

func (f *filters) page(limit, offset int) string {
	f.args = append(f.args, limit+1, offset)
	return fmt.Sprintf(" LIMIT $%d OFFSET $%d", len(f.args)-1, len(f.args))
}

// The type of a note as the app reads it: what data does not know is a note.
const noteType = `(CASE WHEN n.data->>'type' IN ('list','template','bookmark') THEN n.data->>'type' ELSE 'note' END)`

// A task's due day, when data has one in the form of a day.
const taskDue = `(CASE WHEN k.data->>'due' ~ '^\d{4}-\d{2}-\d{2}$' THEN k.data->>'due' END)`

// KeyNotes is a read: one page of the notes of a space that match q, newest change first, without their bodies.
// more says whether another page follows.
func (s *Store) KeyNotes(ctx context.Context, key []byte, q cloud.NoteQuery) (list []cloud.Note, more bool, err error) {
	list = []cloud.Note{}
	err = s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		if err := k.Check(q.SpaceID, cloud.KindNote, cloud.KeyRead); err != nil {
			return err
		}
		f := &filters{}
		f.add("n.space_id=$?", q.SpaceID)
		if q.Text != "" {
			f.add("(strpos(lower(n.title),$?)>0 OR strpos(lower(n.body),$?)>0)", strings.ToLower(q.Text))
		}
		if q.Type != "" {
			f.add(noteType+"=$?", q.Type)
		}
		if q.Archived.Set {
			f.add("coalesce(n.data->'archived'='true'::jsonb,false)=$?::boolean", q.Archived.V)
		}
		if q.ProjectID != "" {
			f.add("n.project_id=$?", q.ProjectID)
		}
		columns := strings.Replace(noteColumns, "n.title,n.body,", "n.title,'',", 1)
		query := `SELECT ` + columns + ` FROM ` + noteJoins + ` WHERE ` + strings.Join(f.where, " AND ") + ` ORDER BY n.updated_at DESC,n.id` + f.page(q.Limit, q.Offset)
		rows, err := tx.QueryContext(ctx, query, f.args...)
		if err != nil {
			return err
		}
		defer rows.Close()
		for rows.Next() {
			n, err := scanNote(rows)
			if err != nil {
				return err
			}
			list = append(list, *n.public(true))
		}
		return rows.Err()
	})
	if len(list) > q.Limit {
		list, more = list[:q.Limit], true
	}
	return list, more, err
}

// KeyNote is a read: one note with its text.
func (s *Store) KeyNote(ctx context.Context, key []byte, id string) (cloud.Note, error) {
	var out cloud.Note
	err := s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		n, err := keyNote(ctx, tx, k, id)
		if err == nil {
			out = *n.public(true)
		}
		return err
	})
	return out, err
}

// KeyTasks is a read: one page of the tasks of a space that match q, by due day (those without one last), then
// newest change first.
func (s *Store) KeyTasks(ctx context.Context, key []byte, q cloud.TaskQuery) (list []cloud.Task, more bool, err error) {
	list = []cloud.Task{}
	err = s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		if err := k.Check(q.SpaceID, cloud.KindTask, cloud.KeyRead); err != nil {
			return err
		}
		f := &filters{}
		f.add("k.space_id=$?", q.SpaceID)
		if q.Text != "" {
			f.add("(strpos(lower(coalesce(k.data->>'title','')),$?)>0 OR strpos(lower(coalesce(k.data->>'desc','')),$?)>0)", strings.ToLower(q.Text))
		}
		if q.Done.Set {
			f.add("coalesce(k.data->'done'='true'::jsonb,false)=$?::boolean", q.Done.V)
		}
		if !q.DueFrom.IsZero() {
			f.add(taskDue+">=$?", cloud.FormatDay(q.DueFrom))
		}
		if !q.DueTo.IsZero() {
			f.add(taskDue+"<=$?", cloud.FormatDay(q.DueTo))
		}
		for column, id := range map[string]string{"project_id": q.ProjectID, "note_id": q.NoteID, "parent_id": q.ParentID} {
			if id != "" {
				f.add("k."+column+"=$?", id)
			}
		}
		query := `SELECT ` + taskColumns + ` FROM ` + taskJoins + ` WHERE ` + strings.Join(f.where, " AND ") + ` ORDER BY ` + taskDue + ` ASC NULLS LAST,k.updated_at DESC,k.id` + f.page(q.Limit, q.Offset)
		rows, err := tx.QueryContext(ctx, query, f.args...)
		if err != nil {
			return err
		}
		defer rows.Close()
		for rows.Next() {
			t, err := scanTask(rows)
			if err != nil {
				return err
			}
			list = append(list, *t)
		}
		return rows.Err()
	})
	if len(list) > q.Limit {
		list, more = list[:q.Limit], true
	}
	return list, more, err
}

// KeyTask is a read: one task.
func (s *Store) KeyTask(ctx context.Context, key []byte, id string) (cloud.Task, error) {
	var out cloud.Task
	err := s.keyRead(ctx, key, func(tx *sql.Tx, k cloud.KeyAccess) error {
		t, err := keyTask(ctx, tx, k, id)
		if err == nil {
			out = *t
		}
		return err
	})
	return out, err
}

// ---- projects

// KeyCreateProject is a write: a new project in a space (KeyCreate), with icon, or none known when it is nil. A
// name another project of the space has, as the synchronization compares names, is ErrNameTaken: a key is told,
// where a device would be joined to it.
func (s *Store) KeyCreateProject(ctx context.Context, key []byte, space, name string, icon *string, l cloud.Limits) (cloud.Project, error) {
	var out cloud.Project
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		if err := k.Check(space, cloud.KindProject, cloud.KeyCreate); err != nil {
			return err
		}
		var taken bool
		if err := tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM projects WHERE space_id=$1 AND name_key=$2)`, space, projectKey(strings.TrimSpace(name))).Scan(&taken); err != nil {
			return err
		}
		if taken {
			return cloud.ErrNameTaken
		}
		id, err := newID(ctx, tx)
		if err != nil {
			return err
		}
		o, err := writeProject(ctx, tx, st, cloud.ProjectState{ID: id, SpaceID: space, Name: name, Icon: icon, UpdatedAt: st.now})
		if err == nil {
			err = settled(o)
		}
		if err == nil {
			out = *o.Project
		}
		return err
	})
	return out, err
}

// KeyRenameProject is a write: a project's new name, its new icon, or both (KeyRename). Nil keeps what there is;
// with neither, the project is answered as it is.
func (s *Store) KeyRenameProject(ctx context.Context, key []byte, id string, name, icon *string, revision int64, l cloud.Limits) (cloud.Project, error) {
	var out cloud.Project
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		p, err := keyProject(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = k.Check(p.SpaceID, cloud.KindProject, cloud.KeyRename); err != nil {
			return err
		}
		if err = sameRevision(revision, p.Revision); err != nil {
			return err
		}
		to := p.Name
		if name != nil {
			to = *name
		}
		o, err := writeProject(ctx, tx, st, cloud.ProjectState{ID: id, SpaceID: p.SpaceID, Name: to, Icon: icon, UpdatedAt: st.now, BaseRevision: p.Revision})
		if err == nil {
			err = settled(o)
		}
		if err == nil {
			out = *o.Project
		}
		return err
	})
	return out, err
}

// KeyDeleteProject is a write (KeyDelete): the project goes, and its notes and tasks stay in the space without it.
func (s *Store) KeyDeleteProject(ctx context.Context, key []byte, id string, l cloud.Limits) error {
	return s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		p, err := keyProject(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = k.Check(p.SpaceID, cloud.KindProject, cloud.KeyDelete); err != nil {
			return err
		}
		o, err := deleteProject(ctx, tx, st, cloud.Deletion{Kind: cloud.KindProject, ID: id, DeletedAt: st.now, BaseRevision: p.Revision})
		if err == nil {
			err = settled(o)
		}
		if err == nil {
			_, err = settleLinks(ctx, tx, st)
		}
		return err
	})
}

// ---- notes

// projectLinkFault: a project a note or a task is linked to has to be alive in its space.
func projectLinkFault(ctx context.Context, tx *sql.Tx, o cloud.Opt[string], space string) error {
	if !o.Set || o.Null {
		return nil
	}
	ok, err := linkIn(ctx, tx, "projects", o.V, space)
	if err == nil && !ok {
		err = cloud.InvalidField{Field: "project_id"}
	}
	return err
}

// KeyCreateNote is a write (KeyCreate): a new note in a space, with its text and the type, pinned, archived, tags
// and project of c. It needs no other action: what a note is made with is part of making it.
func (s *Store) KeyCreateNote(ctx context.Context, key []byte, space string, c cloud.NoteChange, l cloud.Limits) (cloud.Note, error) {
	var out cloud.Note
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		if err := k.Check(space, cloud.KindNote, cloud.KeyCreate); err != nil {
			return err
		}
		if fault := c.Fault(c.Type, true); fault != "" {
			return cloud.InvalidField{Field: fault}
		}
		if err := projectLinkFault(ctx, tx, c.ProjectID, space); err != nil {
			return err
		}
		id, err := newID(ctx, tx)
		if err != nil {
			return err
		}
		n := cloud.NoteState{
			ID: id, SpaceID: space, ProjectID: link(c.ProjectID, ""), UpdatedAt: st.now, Data: cloud.NewNoteData(c, st.now),
			Text: &cloud.NoteText{Title: c.Title.V, Body: cloud.PlainLines(c.Body.V), UpdatedAt: st.now, Blobs: []cloud.BlobRef{}},
		}
		o, err := writeNote(ctx, tx, st, n)
		if err == nil {
			err = settled(o)
		}
		if err != nil {
			return err
		}
		return readNoteBack(ctx, tx, st, id, &out)
	})
	return out, err
}

// readNoteBack settles the links the write left and reads the note as it now is, with its text.
func readNoteBack(ctx context.Context, tx *sql.Tx, st *syncState, id string, out *cloud.Note) error {
	if _, err := settleLinks(ctx, tx, st); err != nil {
		return err
	}
	look, err := noteAt(ctx, tx, st.user, id, false)
	if err != nil {
		return err
	}
	if look.note == nil {
		return errors.New("a note a key wrote is not there")
	}
	*out = *look.note.public(true)
	return nil
}

// KeyChangeNote is a write: the fields c sets (title and body with KeyEdit; pinned, archived, tags and project with
// KeyOrganize). A new text always keeps the one it replaces as a version, even within the minutes in which a
// device of the same account writing on would not: a program writing over a note is not its author still typing.
func (s *Store) KeyChangeNote(ctx context.Context, key []byte, id string, c cloud.NoteChange, revision int64, l cloud.Limits) (cloud.Note, error) {
	var out cloud.Note
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		cur, err := keyNote(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = checkAll(k, cur.SpaceID, cloud.KindNote, c.Needs()); err != nil {
			return err
		}
		if err = sameRevision(revision, cur.Revision); err != nil {
			return err
		}
		if fault := c.Fault(cloud.ReadNote(cur.Data).Type, false); fault != "" {
			return cloud.InvalidField{Field: fault}
		}
		if err = projectLinkFault(ctx, tx, c.ProjectID, cur.SpaceID); err != nil {
			return err
		}
		n := cloud.NoteState{
			ID: id, SpaceID: cur.SpaceID, ProjectID: link(c.ProjectID, cur.ProjectID),
			UpdatedAt: st.now, BaseRevision: cur.Revision, Data: cloud.ChangeNote(cur.Data, c),
		}
		if c.Title.Set || c.Body.Set {
			title, body := cur.Text.Title, cur.Text.Body
			if c.Title.Set {
				title = c.Title.V
			}
			if c.Body.Set {
				body = cloud.PlainLines(c.Body.V)
			}
			n.Text = &cloud.NoteText{Title: title, Body: body, UpdatedAt: st.now, BaseRevision: cur.TextRevision, Blobs: cur.Text.Blobs}
			if hash := cloud.TextHash(title, body); cloud.NoteFault(n, l) == "" && !bytes.Equal(hash[:], cur.hash) {
				if _, err = keepVersion(ctx, tx, st, cur, cloud.VersionOverwritten, cur.Text.Title, cur.Text.Body, cur.Text.UpdatedAt, cur.textBy, cur.Text.Blobs); err != nil {
					return err
				}
			}
		}
		o, err := writeNote(ctx, tx, st, n)
		if err == nil {
			err = settled(o)
		}
		if err != nil {
			return err
		}
		return readNoteBack(ctx, tx, st, id, &out)
	})
	return out, err
}

// KeyDeleteNote is a write (KeyDelete): the note goes with its versions; its tasks stay without it.
func (s *Store) KeyDeleteNote(ctx context.Context, key []byte, id string, l cloud.Limits) error {
	return s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		cur, err := keyNote(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = k.Check(cur.SpaceID, cloud.KindNote, cloud.KeyDelete); err != nil {
			return err
		}
		o, err := deleteNote(ctx, tx, st, cloud.Deletion{Kind: cloud.KindNote, ID: id, DeletedAt: st.now, BaseRevision: cur.Revision})
		if err == nil {
			err = settled(o)
		}
		if err == nil {
			_, err = settleLinks(ctx, tx, st)
		}
		return err
	})
}

// ---- tasks

// taskLinksFault checks the links a change sets on a task of space (self is "" for a new task): a project and a
// note alive in the same space; a parent alive in the same space, not the task itself and without a parent of its
// own, for a task that has no subtasks of its own (cloud.MaxTaskLevels). A key is told, where a device would see the
// link cleared.
func taskLinksFault(ctx context.Context, tx *sql.Tx, c cloud.TaskChange, space, self string) error {
	if err := projectLinkFault(ctx, tx, c.ProjectID, space); err != nil {
		return err
	}
	if c.NoteID.Set && !c.NoteID.Null {
		ok, err := linkIn(ctx, tx, "notes", c.NoteID.V, space)
		if err != nil {
			return err
		}
		if !ok {
			return cloud.InvalidField{Field: "note_id"}
		}
	}
	if c.ParentID.Set && !c.ParentID.Null {
		var top, children bool
		err := tx.QueryRowContext(ctx, `SELECT parent_id IS NULL,EXISTS(SELECT 1 FROM tasks WHERE parent_id=$3) FROM tasks WHERE id=$1 AND space_id=$2`, c.ParentID.V, space, nullUUID(self)).Scan(&top, &children)
		if errors.Is(err, sql.ErrNoRows) || (err == nil && (!top || children || c.ParentID.V == self)) {
			return cloud.InvalidField{Field: "parent_id"}
		}
		return err
	}
	return nil
}

func nullUUID(id string) any {
	if id == "" {
		return nil
	}
	return id
}

// today is the caller's day, or the database's in UTC when it gave none.
func (st *syncState) today(given time.Time) time.Time {
	if given.IsZero() {
		return cloud.Today(st.now)
	}
	return given
}

// KeyCreateTask is a write (KeyCreate): a new task in a space with the fields of c, which has no Done. today is the
// caller's day, zero for the database's in UTC: the first day of a recurring task without a due.
func (s *Store) KeyCreateTask(ctx context.Context, key []byte, space string, c cloud.TaskChange, today time.Time, l cloud.Limits) (cloud.Task, error) {
	var out cloud.Task
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		if err := k.Check(space, cloud.KindTask, cloud.KeyCreate); err != nil {
			return err
		}
		if fault := c.Fault(true); fault != "" {
			return cloud.InvalidField{Field: fault}
		}
		if err := taskLinksFault(ctx, tx, c, space, ""); err != nil {
			return err
		}
		id, err := newID(ctx, tx)
		if err != nil {
			return err
		}
		t := cloud.TaskState{
			ID: id, SpaceID: space, ProjectID: link(c.ProjectID, ""), NoteID: link(c.NoteID, ""), ParentID: link(c.ParentID, ""),
			UpdatedAt: st.now, Data: cloud.NewTaskData(c, st.today(today)),
		}
		o, err := writeTask(ctx, tx, st, t)
		if err == nil {
			err = settled(o)
		}
		if err != nil {
			return err
		}
		return readTaskBack(ctx, tx, st, id, &out)
	})
	return out, err
}

func readTaskBack(ctx context.Context, tx *sql.Tx, st *syncState, id string, out *cloud.Task) error {
	if _, err := settleLinks(ctx, tx, st); err != nil {
		return err
	}
	look, err := taskAt(ctx, tx, st.user, id, false)
	if err != nil {
		return err
	}
	if look.task == nil {
		return errors.New("a task a key wrote is not there")
	}
	*out = *look.task
	return nil
}

// KeyChangeTask is a write: the fields c sets, each with its action (cloud.TaskChange.Needs). Done true completes
// the occurrence as the app does (cloud.CompleteTask): a recurring task comes back on its next date, and its
// subtasks without a recurrence come back with it, moved by as many days; done false puts a done task back to do.
// The completion applies after the other fields of c. today is the caller's day, zero for the database's in UTC.
func (s *Store) KeyChangeTask(ctx context.Context, key []byte, id string, c cloud.TaskChange, revision int64, today time.Time, l cloud.Limits) (cloud.Task, error) {
	var out cloud.Task
	err := s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		cur, err := keyTask(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = checkAll(k, cur.SpaceID, cloud.KindTask, c.Needs()); err != nil {
			return err
		}
		if err = sameRevision(revision, cur.Revision); err != nil {
			return err
		}
		if fault := c.Fault(false); fault != "" {
			return cloud.InvalidField{Field: fault}
		}
		if err = taskLinksFault(ctx, tx, c, cur.SpaceID, id); err != nil {
			return err
		}
		day := st.today(today)
		data := cloud.ChangeTask(cur.Data, c, day)
		recurring, shift := false, 0
		if c.Done.Set && c.Done.V {
			data, _, recurring, shift = cloud.CompleteTask(data, day)
		} else if c.Done.Set {
			data, _ = cloud.ReopenTask(data)
		}
		t := cloud.TaskState{
			ID: id, SpaceID: cur.SpaceID, ProjectID: link(c.ProjectID, cur.ProjectID), NoteID: link(c.NoteID, cur.NoteID),
			ParentID: link(c.ParentID, cur.ParentID), UpdatedAt: st.now, BaseRevision: cur.Revision, Data: data,
		}
		o, err := writeTask(ctx, tx, st, t)
		if err == nil {
			err = settled(o)
		}
		if err != nil {
			return err
		}
		if recurring {
			if err = followParent(ctx, tx, st, id, shift); err != nil {
				return err
			}
		}
		return readTaskBack(ctx, tx, st, id, &out)
	})
	return out, err
}

// followParent brings back the subtasks without a recurrence of a recurring task that was completed, moved by shift
// days (cloud.FollowParent). A subtask with a recurrence of its own keeps its cadence.
func followParent(ctx context.Context, tx *sql.Tx, st *syncState, parent string, shift int) error {
	rows, err := tx.QueryContext(ctx, `SELECT `+taskColumns+` FROM `+taskJoins+` WHERE k.parent_id=$1 ORDER BY k.id`, parent)
	if err != nil {
		return err
	}
	var children []*cloud.Task
	for rows.Next() {
		t, err := scanTask(rows)
		if err != nil {
			rows.Close()
			return err
		}
		children = append(children, t)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return err
	}
	for _, c := range children {
		if cloud.ReadTask(c.Data).Recurrence != nil {
			continue
		}
		o, err := writeTask(ctx, tx, st, cloud.TaskState{
			ID: c.ID, SpaceID: c.SpaceID, ProjectID: c.ProjectID, NoteID: c.NoteID, ParentID: c.ParentID,
			UpdatedAt: st.now, BaseRevision: c.Revision, Data: cloud.FollowParent(c.Data, shift),
		})
		if err == nil {
			err = settled(o)
		}
		if err != nil {
			return err
		}
	}
	return nil
}

// KeyDeleteTask is a write (KeyDelete): the task goes; its subtasks stay without it.
func (s *Store) KeyDeleteTask(ctx context.Context, key []byte, id string, l cloud.Limits) error {
	return s.keyWrite(ctx, key, l, func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error {
		cur, err := keyTask(ctx, tx, k, id)
		if err != nil {
			return err
		}
		if err = k.Check(cur.SpaceID, cloud.KindTask, cloud.KeyDelete); err != nil {
			return err
		}
		o, err := deleteTask(ctx, tx, st, cloud.Deletion{Kind: cloud.KindTask, ID: id, DeletedAt: st.now, BaseRevision: cur.Revision})
		if err == nil {
			err = settled(o)
		}
		if err == nil {
			_, err = settleLinks(ctx, tx, st)
		}
		return err
	})
}
