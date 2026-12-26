package postgres

import (
	"context"
	"database/sql"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// Sync is one POST /v1/sync (httpapi.ContentStore): a write through s.write that applies what the client changed
// and reads one page of what changed for it, in one transaction, so that the client sees one coherent state
// across kinds that refer to one another. Each later phase adds its kind.
//
// Before anything is written:
//   - a negative since, or a page that cloud.ParsePage refuses → ErrInvalid;
//   - an epoch that is not the account's, a since past the account's head, or any base_revision past it →
//     cloud.ResetRequired with the account's epoch, and nothing is written.
//
// Then, in this order (docs/API.md, "Ordine nella transazione"). Deletions come after writes so that what the
// request moves leaves its parent before the parent goes; project deletions come before projects so that a
// deleted project frees its name for another in the same request.
//
//  1. spaces created and changed (syncSpaces with the spaces only): owner only for a space that exists;
//  2. project deletions, then projects (sync_projects.go);
//  3. notes (writeNote), in the order sent;
//  4. tasks (writeTask): those without parent_id first, then the others, each group in the order sent;
//  5. deletions of notes and tasks (deleteNote, deleteTask), then copyBlobRefs for the notes that changed space:
//     before step 6, so that a note moved out of a space the request deletes takes its images along;
//  6. space deletions (syncSpaces with the deletions only), each writing first the tombstones of what is still
//     in it (endSpaceContent);
//  7. settleLinks;
//  8. every outcome that carries a record is read again: a later step of the same request may have changed it
//     or deleted it. A note's outcome says then which images its text declares and its space does not hold;
//  9. the caller's head, the page of the pull (pullPage) and the snapshot of its spaces (spacesSnapshot), read
//     from this same transaction.
//
// An outcome is written for every project, note, task and deletion of the request, in the order of the request's
// lists (projects, notes, tasks, deleted), whatever the order they were applied in.
func (s *Store) Sync(ctx context.Context, token []byte, r cloud.SyncRequest) (cloud.SyncDelta, error) {
	var out cloud.SyncDelta
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		var err error
		out, err = syncRound(ctx, tx, w, p.UserID, r)
		return err
	})
	return out, err
}

func syncRound(ctx context.Context, tx *sql.Tx, w *writing, user string, r cloud.SyncRequest) (cloud.SyncDelta, error) {
	var head int64
	var epoch string
	var now time.Time
	if err := tx.QueryRowContext(ctx, `SELECT revision,sync_epoch::text,clock_timestamp() FROM users WHERE id=$1`, user).Scan(&head, &epoch, &now); err != nil {
		return cloud.SyncDelta{}, err
	}
	if r.Since < 0 {
		return cloud.SyncDelta{}, cloud.ErrInvalid
	}
	first := r.Page == ""
	var page cloud.Page
	if !first {
		var err error
		if page, err = cloud.ParsePage(r.Page); err != nil {
			return cloud.SyncDelta{}, err
		}
	}
	for _, d := range r.Deleted {
		if d.Kind != cloud.KindProject && d.Kind != cloud.KindNote && d.Kind != cloud.KindTask {
			return cloud.SyncDelta{}, cloud.ErrInvalid
		}
	}
	// A cursor or a base past the head was issued by another history of this account, as is another epoch: the
	// client starts again instead of failing at every round, or skipping revisions issued twice.
	ahead := (r.Epoch != "" && r.Epoch != epoch) || r.Since > head
	for _, p := range r.Projects {
		ahead = ahead || p.BaseRevision > head
	}
	for _, n := range r.Notes {
		ahead = ahead || n.BaseRevision > head || (n.Text != nil && n.Text.BaseRevision > head)
	}
	for _, t := range r.Tasks {
		ahead = ahead || t.BaseRevision > head
	}
	for _, d := range r.Deleted {
		ahead = ahead || d.BaseRevision > head
	}
	if ahead {
		return cloud.SyncDelta{}, cloud.ResetRequired{Epoch: epoch}
	}
	// A page is issued with the head of its round, and for a cursor that is not past it.
	if !first && (page.Until > head || r.Since > page.Until) {
		return cloud.SyncDelta{}, cloud.ErrInvalid
	}
	limits := r.Limits
	if limits.PageRecords <= 0 {
		limits = cloud.DefaultLimits
	}
	st := &syncState{user: user, now: now, limits: limits, w: w, deletingSpaces: map[string]bool{}}
	rejected := []string{}
	// 1. Spaces created and changed.
	if r.SyncSpaces {
		for _, d := range r.DeletedSpaces {
			st.deletingSpaces[d.ID] = true
		}
		merged, err := syncSpaces(ctx, tx, w, user, cloud.Command{Spaces: r.Spaces})
		if err != nil {
			return cloud.SyncDelta{}, err
		}
		rejected = rejectedBy(rejected, merged)
	}
	// 2. Project deletions first: one that frees a name lets a project in this same request take it.
	deletions := make([]cloud.SyncOutcome, len(r.Deleted))
	for i, d := range r.Deleted {
		if d.Kind != cloud.KindProject {
			continue
		}
		var err error
		if deletions[i], err = deleteProject(ctx, tx, st, d); err != nil {
			return cloud.SyncDelta{}, err
		}
	}
	outcomes := make([]cloud.SyncOutcome, 0, len(r.Projects)+len(r.Notes)+len(r.Tasks)+len(r.Deleted))
	for _, v := range r.Projects {
		o, err := writeProject(ctx, tx, st, v)
		if err != nil {
			return cloud.SyncDelta{}, err
		}
		outcomes = append(outcomes, o)
	}
	// 3. Notes, in the order sent.
	for _, n := range r.Notes {
		o, err := writeNote(ctx, tx, st, n)
		if err != nil {
			return cloud.SyncDelta{}, err
		}
		outcomes = append(outcomes, o)
	}
	// 4. Tasks: those without a parent first, then the subtasks, each group in the order sent. The outcomes keep
	// the order of the request.
	tasks := make([]cloud.SyncOutcome, len(r.Tasks))
	for _, subtasks := range []bool{false, true} {
		for i, t := range r.Tasks {
			if (t.ParentID != "") != subtasks {
				continue
			}
			var err error
			if tasks[i], err = writeTask(ctx, tx, st, t); err != nil {
				return cloud.SyncDelta{}, err
			}
		}
	}
	outcomes = append(outcomes, tasks...)
	// 5. Deletions of notes and tasks, in the order sent.
	for i, d := range r.Deleted {
		var err error
		switch d.Kind {
		case cloud.KindNote:
			deletions[i], err = deleteNote(ctx, tx, st, d)
		case cloud.KindTask:
			deletions[i], err = deleteTask(ctx, tx, st, d)
		}
		if err != nil {
			return cloud.SyncDelta{}, err
		}
	}
	outcomes = append(outcomes, deletions...)
	// The images of the notes that changed space, while the spaces they left still hold them.
	if err := copyBlobRefs(ctx, tx, st); err != nil {
		return cloud.SyncDelta{}, err
	}
	// 6. Space deletions, after what the request moves out of them.
	if r.SyncSpaces {
		merged, err := syncSpaces(ctx, tx, w, user, cloud.Command{Deleted: r.DeletedSpaces})
		if err != nil {
			return cloud.SyncDelta{}, err
		}
		rejected = rejectedBy(rejected, merged)
	}
	// 7. The links the request left broken.
	if _, err := settleLinks(ctx, tx, st); err != nil {
		return cloud.SyncDelta{}, err
	}
	// 8. A later step of this same request may have changed or deleted a record an outcome carries.
	for i := range outcomes {
		o := &outcomes[i]
		var err error
		switch {
		case o.Project != nil:
			o.Project, o.Deleted, _, err = projectAt(ctx, tx, user, o.Project.ID, false)
		case o.Note != nil:
			withText := o.Note.Text != nil
			var look noteLook
			if look, err = noteAt(ctx, tx, user, o.Note.ID, false); err == nil {
				o.Note, o.Deleted = nil, look.gone
				if look.note != nil {
					o.Note = look.note.public(withText)
					o.MissingBlobs, err = missingBlobs(ctx, tx, look.note.SpaceID, look.note.Text.Blobs)
				}
			}
		case o.Task != nil:
			var look taskLook
			if look, err = taskAt(ctx, tx, user, o.Task.ID, false); err == nil {
				o.Task, o.Deleted = look.task, look.gone
			}
		}
		if err != nil {
			return cloud.SyncDelta{}, err
		}
	}
	// 9. The head, the page and the spaces, from this same transaction.
	out := cloud.SyncDelta{Epoch: epoch, Outcomes: outcomes}
	if err := tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, user).Scan(&out.Revision); err != nil {
		return cloud.SyncDelta{}, err
	}
	if err := pullPage(ctx, tx, user, r.Since, page, first, out.Revision, limits, &out); err != nil {
		return cloud.SyncDelta{}, err
	}
	spaces, err := spacesSnapshot(ctx, tx, user)
	if err != nil {
		return cloud.SyncDelta{}, err
	}
	spaces.Revision, spaces.Rejected = out.Revision, rejected
	out.Spaces = spaces
	return out, nil
}

// rejectedBy adds the space IDs a merge refused, each once.
func rejectedBy(all []string, r cloud.SyncResult) []string {
	for _, id := range r.Rejected {
		found := false
		for _, known := range all {
			found = found || known == id
		}
		if !found {
			all = append(all, id)
		}
	}
	return all
}
