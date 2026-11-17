package postgres

import (
	"bytes"
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Notes in a synchronization (docs/API.md, "Note"). Migration 011.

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
	// spaces: the spaces this request changed something in, where settleLinks looks for broken links.
	spaces map[string]bool
}

// touch moves the heads of a space's members to revision, and remembers the space for settleLinks.
func (st *syncState) touch(ctx context.Context, tx *sql.Tx, space string, revision int64) error {
	if st.spaces == nil {
		st.spaces = map[string]bool{}
	}
	st.spaces[space] = true
	return st.w.touchSpace(ctx, tx, space, revision)
}

// writeNote applies one note of a request and returns its outcome. In this order, stopping at the first that
// answers:
//
//  1. cloud.NoteFault, or data PostgreSQL can't keep (dataFault, sync_tasks.go) → "invalid", with the reason, and
//     no record.
//  2. The caller is not a member of n.SpaceID, or the space does not exist → "invalid_space", no record.
//  3. noteAt(n.ID):
//     - alive in a space the caller is not in, or known only by tombstones of spaces the caller is not in →
//     "id_taken", no record: the outcome must not say anything about what the caller can't see;
//     - alive in another space the caller is in, and n.BaseRevision is 0 → "id_taken": a creation never moves
//     an existing record. With a base that is not 0 it is a move, decided at step 5.
//  4. The note is not alive (never seen, or a tombstone the caller can see) and n.Text is nil → "text_required".
//  5. Header: cloud.Decide(n.BaseRevision, n.UpdatedAt, stored header, now), where the stored header is the note's
//     revision and updated_at, or its tombstone's revision and deleted_at, or zero. Accepted: space, project, data
//     and updated_at become the client's, updated_by the caller. Accepted with the same space, project and data
//     is no change. A note that is not alive comes back only when its header wins: otherwise the outcome carries
//     its tombstone, and its text is not kept (there is no note to keep a version of).
//  6. Text, when n.Text is there: cloud.Decide(Text.BaseRevision, Text.UpdatedAt, stored text, now), where the
//     stored text is text_revision and text_updated_at.
//     - same cloud.TextHash as the stored text → nothing to do: a repeated send;
//     - accepted → keepVersion(overwritten) for the text it replaces, unless its own author is still writing it
//     (the same account, from that text, within Limits.VersionWindow of when the server took it); then title,
//     body, hash, blobs, text_updated_at become the client's, text_by the caller, text_accepted_at now;
//     - not accepted → keepVersion(lost) for the client's text; its ID is the outcome's SavedVersion.
//     A note being created takes its text whatever Decide says.
//  7. If steps 5 and 6 changed nothing, no revision is taken: a retry with the same data is free, and so is a
//     text that lost (its version is saved; the note is as it was). Otherwise one revision: `revision` takes it,
//     and `text_revision` too when the text changed OR the note changed space: who is only in the space it
//     arrives in may have dropped it when it left, and needs the text again. The tombstone of the ID in the space
//     the note now is in is removed, a note that changed space leaves a tombstone in the one it left (leaveTrace,
//     integrity.go) and is added to st.moved, and both spaces are touched.
//  8. The outcome is "settled" with the note as it now is. Its Text is set only when the client sent a text and
//     the server's is another one (it lost, at step 6): the client then takes the server's. MissingBlobs (the
//     images its blobs declare and the space does not hold) comes with phase 5.
//
// A note moved out of a space the same request deletes leaves it even when its header lost, as it is now.
//
// Links are not checked here: a project that is not in the note's space is cleared by settleLinks at the end of
// the request, and the outcome is read again after it.
func writeNote(ctx context.Context, tx *sql.Tx, st *syncState, n cloud.NoteState) (cloud.SyncOutcome, error) {
	out := cloud.SyncOutcome{Kind: cloud.KindNote, ID: n.ID, Code: cloud.OutcomeSettled}
	fault, err := dataFault(ctx, tx, cloud.NoteFault(n, st.limits), n.Data)
	if err != nil {
		return out, err
	}
	if fault != "" {
		out.Code, out.Reason = cloud.OutcomeInvalid, fault
		return out, nil
	}
	kind, role, _, err := spaceKindOf(ctx, tx, st.user, n.SpaceID)
	if err != nil {
		return out, err
	}
	if kind != liveSpace || !cloud.Can(role, cloud.ActContent) {
		out.Code = cloud.OutcomeInvalidSpace
		return out, nil
	}
	look, err := noteAt(ctx, tx, st.user, n.ID, true)
	if err != nil {
		return out, err
	}
	cur := look.note
	if look.hidden || (cur != nil && cur.SpaceID != n.SpaceID && n.BaseRevision == 0) {
		out.Code = cloud.OutcomeIDTaken
		return out, nil
	}
	if cur == nil && n.Text == nil {
		out.Code = cloud.OutcomeTextRequired
		return out, nil
	}
	var stored cloud.Stored
	if cur != nil {
		stored = cloud.Stored{Revision: cur.Revision, At: cur.UpdatedAt}
	} else if look.gone != nil {
		stored = cloud.Stored{Revision: look.gone.Revision, At: look.gone.DeletedAt}
	}
	headerWins, at := cloud.Decide(n.BaseRevision, n.UpdatedAt, stored, st.now)
	if cur == nil {
		if !headerWins {
			out.Deleted = look.gone
			return out, nil
		}
		return createNote(ctx, tx, st, n, at, out)
	}

	// 5. The header.
	space, headerChanged := cur.SpaceID, false
	switch {
	case headerWins:
		var sameData bool
		if err = tx.QueryRowContext(ctx, `SELECT data=$2::jsonb FROM notes WHERE id=$1`, n.ID, string(n.Data)).Scan(&sameData); err != nil {
			return out, err
		}
		if n.SpaceID != cur.SpaceID || n.ProjectID != cur.ProjectID || !sameData {
			headerChanged, space = true, n.SpaceID
			if _, err = tx.ExecContext(ctx, `UPDATE notes SET space_id=$2,project_id=nullif($3,'')::uuid,data=$4::jsonb,updated_at=$5,updated_by=$6 WHERE id=$1`,
				n.ID, n.SpaceID, n.ProjectID, string(n.Data), at, st.user); err != nil {
				return out, err
			}
		}
	case n.SpaceID != cur.SpaceID && st.deletingSpaces[cur.SpaceID]:
		// The edit lost, the move doesn't: it goes as it is now.
		headerChanged, space = true, n.SpaceID
		if _, err = tx.ExecContext(ctx, `UPDATE notes SET space_id=$2 WHERE id=$1`, n.ID, n.SpaceID); err != nil {
			return out, err
		}
	}

	// 6. The text.
	textChanged, textLost := false, false
	if n.Text != nil {
		hash := cloud.TextHash(n.Text.Title, n.Text.Body)
		if !bytes.Equal(hash[:], cur.hash) {
			accept, textAt := cloud.Decide(n.Text.BaseRevision, n.Text.UpdatedAt, cloud.Stored{Revision: cur.TextRevision, At: cur.Text.UpdatedAt}, st.now)
			if accept {
				writingOn := cur.textBy == st.user && n.Text.BaseRevision == cur.TextRevision && st.now.Sub(cur.acceptedAt) < st.limits.VersionWindow
				if !writingOn {
					if _, err = keepVersion(ctx, tx, st, cur, cloud.VersionOverwritten, cur.Text.Title, cur.Text.Body, cur.Text.UpdatedAt, cur.textBy, cur.Text.Blobs); err != nil {
						return out, err
					}
				}
				if err = setText(ctx, tx, n.ID, n.Text.Title, n.Text.Body, n.Text.Blobs, textAt, st.user, st.now); err != nil {
					return out, err
				}
				textChanged = true
			} else {
				_, lostAt := cloud.Decide(0, n.Text.UpdatedAt, cloud.Stored{}, st.now)
				if out.SavedVersion, err = keepVersion(ctx, tx, st, cur, cloud.VersionLost, n.Text.Title, n.Text.Body, lostAt, st.user, n.Text.Blobs); err != nil {
					return out, err
				}
				textLost = true
			}
		}
	}

	// 7. One revision for what changed.
	if headerChanged || textChanged {
		rev, err := st.w.next(ctx, tx)
		if err != nil {
			return out, err
		}
		moved := space != cur.SpaceID
		if _, err = tx.ExecContext(ctx, `UPDATE notes SET revision=$2,text_revision=CASE WHEN $3 THEN $2 ELSE text_revision END WHERE id=$1`, n.ID, rev, textChanged || moved); err != nil {
			return out, err
		}
		if _, err = tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind='note' AND id=$1 AND space_id=$2`, n.ID, space); err != nil {
			return out, err
		}
		if moved {
			if err = leaveTrace(ctx, tx, cloud.KindNote, n.ID, cur.SpaceID, space, st.now, rev); err != nil {
				return out, err
			}
			st.moved = append(st.moved, n.ID)
			if err = st.touch(ctx, tx, cur.SpaceID, rev); err != nil {
				return out, err
			}
		}
		if err = st.touch(ctx, tx, space, rev); err != nil {
			return out, err
		}
	}

	// 8. The note as it now is.
	now, err := noteAt(ctx, tx, st.user, n.ID, false)
	if err != nil || now.note == nil {
		return out, err
	}
	out.Note = now.note.public(textLost)
	return out, nil
}

// createNote makes a note the server does not hold alive: one it never saw, or one coming back from its tombstone.
func createNote(ctx context.Context, tx *sql.Tx, st *syncState, n cloud.NoteState, at time.Time, out cloud.SyncOutcome) (cloud.SyncOutcome, error) {
	rev, err := st.w.next(ctx, tx)
	if err != nil {
		return out, err
	}
	_, textAt := cloud.Decide(0, n.Text.UpdatedAt, cloud.Stored{}, st.now)
	hash := cloud.TextHash(n.Text.Title, n.Text.Body)
	if _, err = tx.ExecContext(ctx, `INSERT INTO notes(id,space_id,project_id,updated_at,revision,updated_by,data,title,body,text_updated_at,text_revision,text_hash,text_by,text_accepted_at,blobs)
VALUES($1,$2,nullif($3,'')::uuid,$4,$5,$6,$7::jsonb,$8,$9,$10,$5,$11,$6,$12,$13::jsonb)`,
		n.ID, n.SpaceID, n.ProjectID, at, rev, st.user, string(n.Data), n.Text.Title, n.Text.Body, textAt, hash[:], st.now, blobsJSON(n.Text.Blobs)); err != nil {
		return out, err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind='note' AND id=$1 AND space_id=$2`, n.ID, n.SpaceID); err != nil {
		return out, err
	}
	if err = st.touch(ctx, tx, n.SpaceID, rev); err != nil {
		return out, err
	}
	look, err := noteAt(ctx, tx, st.user, n.ID, false)
	if err == nil && look.note != nil {
		out.Note = look.note.public(false)
	}
	return out, err
}

// setText makes a text the note's own.
func setText(ctx context.Context, tx *sql.Tx, id, title, body string, blobs []cloud.BlobRef, at time.Time, by string, now time.Time) error {
	hash := cloud.TextHash(title, body)
	_, err := tx.ExecContext(ctx, `UPDATE notes SET title=$2,body=$3,text_hash=$4,blobs=$5::jsonb,text_updated_at=$6,text_by=$7,text_accepted_at=$8 WHERE id=$1`,
		id, title, body, hash[:], blobsJSON(blobs), at, by, now)
	return err
}

// deleteNote applies one deletion of a note. "invalid" for a zero deleted_at or a negative base; "id_taken" as in
// writeNote when the caller can't see it. Otherwise cloud.Decide(base, deleted_at, stored, now), where the stored
// instant is the later of updated_at and text_updated_at: a deletion older than the last thing written loses.
// Accepted: the note goes (its versions with it, by cascade), its tombstone stays in its space with one revision,
// and the space is touched, so that settleLinks clears note_id on its tasks, which stay. The outcome is "settled"
// with the tombstone, or with the note when the deletion lost; a note already deleted answers with its tombstone
// and takes no revision; a note the server never saw answers "settled" with nothing, and no tombstone is written.
func deleteNote(ctx context.Context, tx *sql.Tx, st *syncState, d cloud.Deletion) (cloud.SyncOutcome, error) {
	out := cloud.SyncOutcome{Kind: cloud.KindNote, ID: d.ID, Code: cloud.OutcomeSettled}
	if fault := deletionFault(d); fault != "" {
		out.Code, out.Reason = cloud.OutcomeInvalid, fault
		return out, nil
	}
	look, err := noteAt(ctx, tx, st.user, d.ID, true)
	if err != nil {
		return out, err
	}
	if look.hidden {
		out.Code = cloud.OutcomeIDTaken
		return out, nil
	}
	cur := look.note
	if cur == nil {
		out.Deleted = look.gone
		return out, nil
	}
	latest := cur.UpdatedAt
	if cur.Text.UpdatedAt.After(latest) {
		latest = cur.Text.UpdatedAt
	}
	accept, at := cloud.Decide(d.BaseRevision, d.DeletedAt, cloud.Stored{Revision: cur.Revision, At: latest}, st.now)
	if !accept {
		out.Note = cur.public(false)
		return out, nil
	}
	rev, err := st.w.next(ctx, tx)
	if err != nil {
		return out, err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM notes WHERE id=$1`, d.ID); err != nil {
		return out, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,space_id,deleted_at,revision) VALUES('note',$1,$2,$3,$4)
ON CONFLICT (kind,id,space_id) WHERE space_id IS NOT NULL DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, d.ID, cur.SpaceID, at, rev); err != nil {
		return out, err
	}
	if err = st.touch(ctx, tx, cur.SpaceID, rev); err != nil {
		return out, err
	}
	out.Deleted = &cloud.ContentDeletion{Kind: cloud.KindNote, ID: d.ID, SpaceID: cur.SpaceID, DeletedAt: at, Revision: rev}
	return out, nil
}

// storedNote is a note as noteAt reads it: the note with its text, and what only the server uses.
type storedNote struct {
	cloud.Note
	hash       []byte
	acceptedAt time.Time
	textBy     string // the account that wrote the text; empty when it was deleted
}

// public is the note for an answer: with its text, or without.
func (n *storedNote) public(withText bool) *cloud.Note {
	v := n.Note
	if !withText {
		v.Text = nil
	} else {
		text := *n.Text
		v.Text = &text
	}
	return &v
}

// noteLook is what the server knows about a note ID, for one caller.
type noteLook struct {
	note *storedNote // alive, with its text
	gone *cloud.ContentDeletion
	// hidden: the ID is alive in a space the caller is not in, or known only by tombstones the caller does not
	// hold (see noteAt).
	hidden bool
}

// The columns of a note and its text, with updated_by and text.updated_by as memberships of the note's space.
const noteColumns = `n.id::text,n.space_id::text,coalesce(n.project_id::text,''),n.updated_at,n.revision,coalesce(um.id::text,''),n.data::text,n.text_revision,
n.title,n.body,n.text_updated_at,coalesce(tm.id::text,''),n.blobs::text,n.text_hash,n.text_accepted_at,coalesce(n.text_by::text,'')`

const noteJoins = `notes n LEFT JOIN space_memberships um ON um.space_id=n.space_id AND um.user_id=n.updated_by
LEFT JOIN space_memberships tm ON tm.space_id=n.space_id AND tm.user_id=n.text_by`

func scanNote(row scanner, extra ...any) (*storedNote, error) {
	n := &storedNote{}
	n.Text = &cloud.StoredText{}
	var data, blobs string
	err := row.Scan(append([]any{&n.ID, &n.SpaceID, &n.ProjectID, &n.UpdatedAt, &n.Revision, &n.UpdatedBy, &data, &n.TextRevision,
		&n.Text.Title, &n.Text.Body, &n.Text.UpdatedAt, &n.Text.UpdatedBy, &blobs, &n.hash, &n.acceptedAt, &n.textBy}, extra...)...)
	if err != nil {
		return nil, err
	}
	n.Data = []byte(data)
	n.UpdatedAt, n.Text.UpdatedAt = n.UpdatedAt.UTC(), n.Text.UpdatedAt.UTC()
	n.Text.Blobs = blobsFrom(blobs)
	return n, nil
}

// noteAt looks a note ID up for user: alive first, then its tombstones. Among several tombstones (the note moved
// between spaces and was then deleted) the one with the highest revision is the note's end.
//
// strict is for a write: the only tombstones that count are those of spaces the user is in now, so that an ID
// known only from a space that is gone, or that the user left, is taken (docs/API.md, "ID e space"). Without it,
// for an answer, the user also sees the tombstones of spaces deleted while they were in them (tombstoneSeen).
func noteAt(ctx context.Context, tx *sql.Tx, user, id string, strict bool) (noteLook, error) {
	var member bool
	n, err := scanNote(tx.QueryRowContext(ctx, `SELECT `+noteColumns+`,EXISTS(SELECT 1 FROM space_memberships m WHERE m.space_id=n.space_id AND m.user_id=$1) FROM `+noteJoins+` WHERE n.id=$2`, user, id), &member)
	if err == nil {
		if !member {
			return noteLook{hidden: true}, nil
		}
		return noteLook{note: n}, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return noteLook{}, err
	}
	gone, hidden, err := tombstoneAt(ctx, tx, cloud.KindNote, user, id, strict)
	return noteLook{gone: gone, hidden: hidden}, err
}

// tombstoneAt is the end of a record that is not alive, as user may see it (noteAt says which tombstones count).
// hidden: there are tombstones of the ID, and none that counts.
func tombstoneAt(ctx context.Context, tx *sql.Tx, kind cloud.Kind, user, id string, strict bool) (*cloud.ContentDeletion, bool, error) {
	counts := tombstoneSeen
	if strict {
		counts = tombstoneHeld
	}
	d := cloud.ContentDeletion{Kind: kind}
	var space sql.NullString
	var ok bool
	err := tx.QueryRowContext(ctx, `SELECT t.id::text,t.space_id::text,t.deleted_at,t.revision,`+counts+` AS ok FROM content_tombstones t WHERE t.kind=$3 AND t.id=$2 ORDER BY ok DESC,t.revision DESC LIMIT 1`,
		user, id, string(kind)).Scan(&d.ID, &space, &d.DeletedAt, &d.Revision, &ok)
	switch {
	case errors.Is(err, sql.ErrNoRows):
		return nil, false, nil
	case err != nil:
		return nil, false, err
	case !ok:
		return nil, true, nil
	}
	d.SpaceID, d.DeletedAt = space.String, d.DeletedAt.UTC()
	return &d, false, nil
}

// keepVersion sets a text aside as a version of its note (docs/API.md, "Versioni") and returns the version's ID.
// author is the account that wrote that text, empty when unknown; the version keeps their name in the note's
// space now.
//
// Nothing new is kept when the text is the same as:
//   - the note's current text, for a text that lost: it is not a conflict, and "" is returned;
//   - the note's newest version: the same text is never kept twice in a row, and that version's ID is returned.
//
// Whether a text that is overwritten deserves a version at all (its author may still be writing it) is decided by
// the caller. After inserting, the note's versions beyond Limits.NoteVersions are deleted, oldest saved_at first.
func keepVersion(ctx context.Context, tx *sql.Tx, st *syncState, note *storedNote, reason, title, body string, at time.Time, author string, blobs []cloud.BlobRef) (string, error) {
	hash := cloud.TextHash(title, body)
	if reason == cloud.VersionLost && bytes.Equal(hash[:], note.hash) {
		return "", nil
	}
	var newest string
	var newestHash []byte
	err := tx.QueryRowContext(ctx, `SELECT id::text,text_hash FROM note_versions WHERE note_id=$1 ORDER BY saved_at DESC,id DESC LIMIT 1`, note.ID).Scan(&newest, &newestHash)
	if err == nil && bytes.Equal(newestHash, hash[:]) {
		return newest, nil
	}
	if err != nil && !errors.Is(err, sql.ErrNoRows) {
		return "", err
	}
	var id string
	if err = tx.QueryRowContext(ctx, `INSERT INTO note_versions(note_id,title,body,text_hash,text_updated_at,blobs,author_id,author_name,reason)
VALUES($1,$2,$3,$4,$5,$6::jsonb,nullif($7,'')::uuid,coalesce((SELECT name FROM space_memberships WHERE space_id=$8 AND user_id=nullif($7,'')::uuid),''),$9) RETURNING id::text`,
		note.ID, title, body, hash[:], at, blobsJSON(blobs), author, note.SpaceID, reason).Scan(&id); err != nil {
		return "", err
	}
	_, err = tx.ExecContext(ctx, `DELETE FROM note_versions WHERE note_id=$1 AND id NOT IN (SELECT id FROM note_versions WHERE note_id=$1 ORDER BY saved_at DESC,id DESC LIMIT $2)`, note.ID, st.limits.NoteVersions)
	return id, err
}

// missingBlobs returns, of the images refs declare, the hashes the space does not hold. Phase 5, migration 013.
func missingBlobs(ctx context.Context, tx *sql.Tx, spaceID string, refs []cloud.BlobRef) ([]string, error) {
	return nil, cloud.ErrNotImplemented
}

// blobJSON is how a note keeps the images its text declares, in its blobs column.
type blobJSON struct {
	File  string `json:"file"`
	W     int    `json:"w"`
	H     int    `json:"h"`
	Bytes int64  `json:"bytes"`
}

func blobsJSON(refs []cloud.BlobRef) string {
	list := make([]blobJSON, 0, len(refs))
	for _, b := range refs {
		list = append(list, blobJSON{b.File, b.W, b.H, b.Bytes})
	}
	out, _ := json.Marshal(list)
	return string(out)
}

func blobsFrom(s string) []cloud.BlobRef {
	var list []blobJSON
	_ = json.Unmarshal([]byte(s), &list)
	refs := make([]cloud.BlobRef, 0, len(list))
	for _, b := range list {
		refs = append(refs, cloud.BlobRef{File: b.File, W: b.W, H: b.H, Bytes: b.Bytes})
	}
	return refs
}
