package postgres

import (
	"bytes"
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// The versions of a note's text, read and brought back (httpapi.VersionStore). Migration 011. They are
// written by keepVersion (sync_notes.go), as a consequence of a synchronization.
//
// All three methods find the note alive in a space the caller is in, or answer ErrNotFound: a note that does not
// exist, one the caller can't see and one that was deleted read the same. A deleted note has no versions: they go
// with it.

// NoteVersions is a read (s.read): the versions newest first by saved_at, then by ID, without Body. AuthorID is
// the author's membership in the note's space today, empty when they left.
func (s *Store) NoteVersions(ctx context.Context, token []byte, noteID string) ([]cloud.NoteVersion, error) {
	list := []cloud.NoteVersion{}
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if _, err := visibleNote(ctx, tx, p.UserID, noteID); err != nil {
			return err
		}
		rows, err := tx.QueryContext(ctx, `SELECT `+versionColumns+`,'' FROM `+versionJoins+` WHERE v.note_id=$1 ORDER BY v.saved_at DESC,v.id DESC`, noteID)
		if err != nil {
			return err
		}
		defer rows.Close()
		for rows.Next() {
			v, err := scanVersion(rows)
			if err != nil {
				return err
			}
			list = append(list, v)
		}
		return rows.Err()
	})
	return list, err
}

// NoteVersion is a read: one version with its Body. A version of another note is ErrNotFound.
func (s *Store) NoteVersion(ctx context.Context, token []byte, noteID, versionID string) (cloud.NoteVersion, error) {
	var v cloud.NoteVersion
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if _, err := visibleNote(ctx, tx, p.UserID, noteID); err != nil {
			return err
		}
		var err error
		v, err = scanVersion(tx.QueryRowContext(ctx, `SELECT `+versionColumns+`,v.body FROM `+versionJoins+` WHERE v.note_id=$1 AND v.id=$2`, noteID, versionID))
		if errors.Is(err, sql.ErrNoRows) {
			err = cloud.ErrNotFound
		}
		return err
	})
	return v, err
}

// RestoreNoteVersion is a write (s.write): the version's title and body become the note's text, as a change made
// by the caller at the database's now. It is not decided by cloud.Decide: it is made on the server from what the
// server holds, so it is causal by construction.
//
//   - The version's hash is the current text's: nothing changes, no revision, the note is returned as it is.
//   - Otherwise the current text is kept as a version (overwritten, always: the time window of keepVersion does
//     not apply to a restore), one revision is taken for `revision` and `text_revision`, text_updated_at and
//     text_accepted_at are now, text_by the caller, and the space is touched.
//   - blobs become those the version was saved with: a version keeps the images its text declared. Those the
//     space no longer holds read as missing, like any other.
//
// The version restored stays in the list. The note returned has its Text. l are the limits the server enforces:
// the versions kept for a note come from there.
func (s *Store) RestoreNoteVersion(ctx context.Context, token []byte, noteID, versionID string, l cloud.Limits) (cloud.Note, error) {
	var note cloud.Note
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		cur, err := visibleNote(ctx, tx, p.UserID, noteID)
		if err != nil {
			return err
		}
		var title, body, blobs string
		var hash []byte
		err = tx.QueryRowContext(ctx, `SELECT title,body,text_hash,blobs::text FROM note_versions WHERE id=$1 AND note_id=$2`, versionID, noteID).Scan(&title, &body, &hash, &blobs)
		if errors.Is(err, sql.ErrNoRows) {
			return cloud.ErrNotFound
		}
		if err != nil {
			return err
		}
		if !bytes.Equal(hash, cur.hash) {
			var now time.Time
			if err = tx.QueryRowContext(ctx, `SELECT clock_timestamp()`).Scan(&now); err != nil {
				return err
			}
			st := &syncState{user: p.UserID, now: now.UTC().Truncate(time.Microsecond), limits: l, w: w}
			if _, err = keepVersion(ctx, tx, st, cur, cloud.VersionOverwritten, cur.Text.Title, cur.Text.Body, cur.Text.UpdatedAt, cur.textBy, cur.Text.Blobs); err != nil {
				return err
			}
			if err = setText(ctx, tx, noteID, title, body, blobsFrom(blobs), st.now, p.UserID, st.now); err != nil {
				return err
			}
			rev, err := w.next(ctx, tx)
			if err != nil {
				return err
			}
			if _, err = tx.ExecContext(ctx, `UPDATE notes SET revision=$2,text_revision=$2 WHERE id=$1`, noteID, rev); err != nil {
				return err
			}
			if err = w.touchSpace(ctx, tx, cur.SpaceID, rev); err != nil {
				return err
			}
			if cur, err = visibleNote(ctx, tx, p.UserID, noteID); err != nil {
				return err
			}
		}
		note = *cur.public(true)
		return nil
	})
	return note, err
}

// visibleNote is the note alive in a space the caller is in, or ErrNotFound: a note that does not exist, one the
// caller can't see and one that was deleted read the same.
func visibleNote(ctx context.Context, tx *sql.Tx, user, noteID string) (*storedNote, error) {
	look, err := noteAt(ctx, tx, user, noteID, true)
	if err != nil {
		return nil, err
	}
	if look.note == nil {
		return nil, cloud.ErrNotFound
	}
	return look.note, nil
}

// The columns of a version, with its author's membership in the space of the note today; the body follows.
const versionColumns = `v.id::text,v.note_id::text,v.title,octet_length(v.title)+octet_length(v.body),v.text_updated_at,v.saved_at,v.reason,coalesce(am.id::text,''),v.author_name`

const versionJoins = `note_versions v JOIN notes n ON n.id=v.note_id LEFT JOIN space_memberships am ON am.space_id=n.space_id AND am.user_id=v.author_id`

func scanVersion(row scanner) (cloud.NoteVersion, error) {
	var v cloud.NoteVersion
	err := row.Scan(&v.ID, &v.NoteID, &v.Title, &v.Bytes, &v.TextUpdatedAt, &v.SavedAt, &v.Reason, &v.AuthorID, &v.AuthorName, &v.Body)
	v.TextUpdatedAt, v.SavedAt = v.TextUpdatedAt.UTC(), v.SavedAt.UTC()
	return v, err
}
