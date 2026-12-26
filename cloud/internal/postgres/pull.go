package postgres

import (
	"context"
	"database/sql"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// The pull: what changed for an account since its cursor (docs/API.md, "Il giro di pull"). Projects, notes, tasks,
// subtasks and deletions.
//
// What an account sees. A record is visible to an account when the account is a member of the record's space;
// nothing else gives access, and the creator of a record has no more right to it than any member.
//
// What is new for an account. A record's revision AS THE CALLER SEES IT is the greater of the row's revision and
// the revision of the caller's membership in the row's space:
//
//	seen = GREATEST(row.revision, membership.revision)
//
// so whoever enters a space receives all of it at the next round, without any row being rewritten, and whoever
// was already in it receives only what changed. A note's text travels when
// GREATEST(note.text_revision, membership.revision) > since.
//
// The round. One request can't carry everything, and a client must receive what a record refers to before the
// record. So a round is ordered by stage (cloud.Stages), then by (seen, key):
//
//   - the first request of a round (no page) fixes `until`, the caller's head after the writes of that request;
//   - every page holds the CURRENT state of the rows with seen > since, rows past `until` included: nothing is
//     held back, so a row changed during the round is at most delivered twice, never skipped;
//   - a page ends at Limits.PageRecords records or Limits.PageBytes of note text, note data and task data, and
//     always holds at least one record;
//   - `more` is true while a stage has rows left or a later stage has any; `page` then says where to go on;
//   - the cursor to save is `since` while `more`, and `until` when the round is over.
//
// Deletions come last and are the tombstones with revision > since (the membership's revision does not count: who
// has just entered has nothing to delete) of the spaces the caller is in or that were deleted while the caller was
// in them (tombstoneSeen), plus the legacy ones of the caller (space_id NULL, from before 009). Two are left out:
// every tombstone when since is 0, and the tombstone of a record the caller can see alive in another of their
// spaces (it moved, it was not deleted).
//
// The key that makes the order total is the ID of a record, and kind:ID:space of a deletion, compared byte by
// byte (COLLATE "C"), so that it is the same whatever the collation of the database.

// pullPage reads one page. since and page come from the request; head is the caller's users.revision after the
// writes. It fills Until, NextSince, More, Page, Projects, Notes, Tasks and Deleted of the delta.
func pullPage(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, first bool, head int64, l cloud.Limits, out *cloud.SyncDelta) error {
	out.Projects, out.Notes, out.Tasks, out.Deleted = []cloud.Project{}, []cloud.Note{}, []cloud.Task{}, []cloud.ContentDeletion{}
	out.Until, out.More, out.Page = head, false, ""
	start := 0
	if !first {
		out.Until = page.Until
		for i, stage := range cloud.Stages {
			if stage == page.Stage {
				start = i
			}
		}
	}
	records, bytes := 0, int64(0)
	for i := start; i < len(cloud.Stages) && !out.More; i++ {
		stage := cloud.Stages[i]
		read := stageReaders[stage]
		if read == nil {
			continue
		}
		// Where this stage goes on from: the page for the stage it names, the start for those after it.
		after := cloud.Page{Until: out.Until, Stage: stage}
		if !first && i == start {
			after.Revision, after.Key = page.Revision, page.Key
		}
		room := l.PageRecords - records
		if room <= 0 {
			// The page is full: the round goes on only if something is left, in this stage or a later one.
			rows, err := read(ctx, tx, user, since, after, 1)
			if err != nil {
				return err
			}
			if len(rows) > 0 {
				out.More, out.Page = true, after.String()
			}
			continue
		}
		rows, err := read(ctx, tx, user, since, after, room+1)
		if err != nil {
			return err
		}
		for j, row := range rows {
			// A page always holds one record, however large.
			if j == room || (records > 0 && bytes+row.bytes > l.PageBytes) {
				out.More, out.Page = true, after.String()
				break
			}
			row.add(out)
			records++
			bytes += row.bytes
			after.Revision, after.Key = row.seen, row.key
		}
	}
	out.NextSince = out.Until
	if out.More {
		out.NextSince = since
	}
	return nil
}

// pulled is one row of a stage, in the order of the round.
type pulled struct {
	seen  int64  // the revision as the caller sees it
	key   string // what makes the order total
	bytes int64  // note text and data, toward Limits.PageBytes
	add   func(*cloud.SyncDelta)
}

// A stageReader reads at most limit rows of one stage that are new for user since the cursor, ordered by (seen,
// key), after the position of page.
type stageReader func(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, limit int) ([]pulled, error)

var stageReaders = map[cloud.Stage]stageReader{
	cloud.StageProjects: pullProjects,
	cloud.StageNotes:    pullNotes,
	cloud.StageTasks:    pullTasks(false),
	cloud.StageSubtasks: pullTasks(true),
	cloud.StageDeleted:  pullDeleted,
}

// pullTasks reads the tasks new for user: those without a parent, or the subtasks. A task is in the stage of what
// it is now: one that gained or lost its parent during a round is read in its new stage, by the revision of that
// change. Its bytes, toward Limits.PageBytes, are its data.
func pullTasks(subtasks bool) stageReader {
	return func(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, limit int) ([]pulled, error) {
		rows, err := tx.QueryContext(ctx, `SELECT `+taskColumns+`,GREATEST(k.revision,m.revision) AS seen
FROM `+taskJoins+` JOIN space_memberships m ON m.space_id=k.space_id AND m.user_id=$1
WHERE (k.parent_id IS NOT NULL)=$6 AND GREATEST(k.revision,m.revision)>$2 AND (GREATEST(k.revision,m.revision),k.id::text COLLATE "C")>($3::bigint,$4::text COLLATE "C")
ORDER BY seen,k.id::text COLLATE "C" LIMIT $5`, user, since, page.Revision, page.Key, limit, subtasks)
		if err != nil {
			return nil, err
		}
		defer rows.Close()
		var out []pulled
		for rows.Next() {
			var seen int64
			t, err := scanTask(rows, &seen)
			if err != nil {
				return nil, err
			}
			out = append(out, pulled{seen: seen, key: t.ID, bytes: int64(len(t.Data)), add: func(d *cloud.SyncDelta) { d.Tasks = append(d.Tasks, *t) }})
		}
		return out, rows.Err()
	}
}

// pullNotes reads the notes new for user. A note's text travels when it is new for user too: when its
// text_revision or user's membership is past since. Its bytes, toward Limits.PageBytes, are its data and the text
// it carries.
func pullNotes(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, limit int) ([]pulled, error) {
	rows, err := tx.QueryContext(ctx, `SELECT `+noteColumns+`,GREATEST(n.text_revision,m.revision)>$2,GREATEST(n.revision,m.revision) AS seen
FROM `+noteJoins+` JOIN space_memberships m ON m.space_id=n.space_id AND m.user_id=$1
WHERE GREATEST(n.revision,m.revision)>$2 AND (GREATEST(n.revision,m.revision),n.id::text COLLATE "C")>($3::bigint,$4::text COLLATE "C")
ORDER BY seen,n.id::text COLLATE "C" LIMIT $5`, user, since, page.Revision, page.Key, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []pulled
	for rows.Next() {
		var withText bool
		var seen int64
		n, err := scanNote(rows, &withText, &seen)
		if err != nil {
			return nil, err
		}
		size := int64(len(n.Data))
		if withText {
			size += int64(len(n.Text.Title) + len(n.Text.Body))
		}
		note := n.public(withText)
		out = append(out, pulled{seen: seen, key: n.ID, bytes: size, add: func(d *cloud.SyncDelta) { d.Notes = append(d.Notes, *note) }})
	}
	return out, rows.Err()
}

func pullProjects(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, limit int) ([]pulled, error) {
	rows, err := tx.QueryContext(ctx, `SELECT p.id::text,p.space_id::text,p.name,p.icon,p.updated_at,p.revision,GREATEST(p.revision,m.revision) AS seen
FROM projects p JOIN space_memberships m ON m.space_id=p.space_id AND m.user_id=$1
WHERE GREATEST(p.revision,m.revision)>$2 AND (GREATEST(p.revision,m.revision),p.id::text COLLATE "C")>($3::bigint,$4::text COLLATE "C")
ORDER BY seen,p.id::text COLLATE "C" LIMIT $5`, user, since, page.Revision, page.Key, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []pulled
	for rows.Next() {
		var p cloud.Project
		var seen int64
		if err = rows.Scan(&p.ID, &p.SpaceID, &p.Name, &p.Icon, &p.UpdatedAt, &p.Revision, &seen); err != nil {
			return nil, err
		}
		p.UpdatedAt = p.UpdatedAt.UTC()
		out = append(out, pulled{seen: seen, key: p.ID, add: func(d *cloud.SyncDelta) { d.Projects = append(d.Projects, p) }})
	}
	return out, rows.Err()
}

func pullDeleted(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, limit int) ([]pulled, error) {
	if since == 0 {
		// Who has nothing has nothing to delete.
		return nil, nil
	}
	rows, err := tx.QueryContext(ctx, `SELECT t.kind,t.id::text,coalesce(t.space_id::text,''),t.deleted_at,t.revision,t.kind||':'||t.id::text||':'||coalesce(t.space_id::text,'') AS key
FROM content_tombstones t
WHERE t.revision>$2 AND (t.revision,t.kind||':'||t.id::text||':'||coalesce(t.space_id::text,'') COLLATE "C")>($3::bigint,$4::text COLLATE "C")
AND `+tombstoneSeen+`
AND NOT EXISTS(SELECT 1 FROM projects p JOIN space_memberships m ON m.space_id=p.space_id AND m.user_id=$1 WHERE t.kind='project' AND p.id=t.id)
AND NOT EXISTS(SELECT 1 FROM notes n JOIN space_memberships m ON m.space_id=n.space_id AND m.user_id=$1 WHERE t.kind='note' AND n.id=t.id)
AND NOT EXISTS(SELECT 1 FROM tasks k JOIN space_memberships m ON m.space_id=k.space_id AND m.user_id=$1 WHERE t.kind='task' AND k.id=t.id)
ORDER BY t.revision,t.kind||':'||t.id::text||':'||coalesce(t.space_id::text,'') COLLATE "C" LIMIT $5`, user, since, page.Revision, page.Key, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []pulled
	for rows.Next() {
		var d cloud.ContentDeletion
		var kind, key string
		if err = rows.Scan(&kind, &d.ID, &d.SpaceID, &d.DeletedAt, &d.Revision, &key); err != nil {
			return nil, err
		}
		d.Kind, d.DeletedAt = cloud.Kind(kind), d.DeletedAt.UTC()
		out = append(out, pulled{seen: d.Revision, key: key, add: func(delta *cloud.SyncDelta) { delta.Deleted = append(delta.Deleted, d) }})
	}
	return out, rows.Err()
}

// spacesSnapshot reads the caller's spaces for the answer: the spaces it is in, each with the caller's role and
// membership, the owner's username and the members (membersOf), and the caller's space tombstones
// with their reason. It is whole in every answer, not paged and not filtered by since: a client compares it with
// what it has.
func spacesSnapshot(ctx context.Context, tx *sql.Tx, user string) (cloud.SyncResult, error) {
	spaces, err := spaceList(ctx, tx, user, "")
	if err != nil {
		return cloud.SyncResult{}, err
	}
	deleted, err := tombstones(ctx, tx, user)
	if err != nil {
		return cloud.SyncResult{}, err
	}
	return cloud.SyncResult{Spaces: spaces, Deleted: deleted, Rejected: []string{}}, nil
}
