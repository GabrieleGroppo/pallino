package postgres

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// Which space holds which image (httpapi.BlobIndex). Migration 013. The files are in a blob.Store; this is their
// index: table blobs, one row per (space, hash). The same file can be held by several spaces, and no client can
// tell: a space that does not hold an image answers 404 even when the file is on the disk.
//
// Hashes travel as 64 lowercase hex characters and are kept as 32 bytes.

// Blob is a read (s.read). ErrNotFound when the caller is not in the space or the space has no such row.
func (s *Store) Blob(ctx context.Context, token []byte, spaceID, sha256 string) (cloud.BlobInfo, error) {
	b := cloud.BlobInfo{SHA256: sha256}
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if err := contentMember(ctx, tx, p.UserID, spaceID); err != nil {
			return err
		}
		err := tx.QueryRowContext(ctx, `SELECT bytes,mime FROM blobs WHERE space_id=$1 AND sha256=decode($2,'hex')`, spaceID, sha256).Scan(&b.Bytes, &b.Mime)
		if errors.Is(err, sql.ErrNoRows) {
			return cloud.ErrNotFound
		}
		return err
	})
	return b, err
}

// BlobRoom is a read. held when the row is there. Otherwise ErrQuota when the sum of the space's rows plus bytes
// would pass l.SpaceBlobBytes. l are the limits the server enforces.
func (s *Store) BlobRoom(ctx context.Context, token []byte, spaceID, sha256 string, bytes int64, l cloud.Limits) (bool, error) {
	var held bool
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if err := contentMember(ctx, tx, p.UserID, spaceID); err != nil {
			return err
		}
		var err error
		held, err = blobRoom(ctx, tx, spaceID, sha256, bytes, l)
		return err
	})
	return held, err
}

// blobRoom says whether the space holds the hash, and otherwise whether bytes more fit in it.
func blobRoom(ctx context.Context, tx *sql.Tx, spaceID, sha256 string, bytes int64, l cloud.Limits) (held bool, err error) {
	var used int64
	if err = tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM blobs WHERE space_id=$1 AND sha256=decode($2,'hex')),coalesce(sum(bytes),0) FROM blobs WHERE space_id=$1`,
		spaceID, sha256).Scan(&held, &used); err != nil {
		return false, err
	}
	if !held && used+bytes > l.SpaceBlobBytes {
		return false, cloud.ErrQuota
	}
	return held, nil
}

// AddBlob is a write (s.write) that takes no revision and touches nobody: an image is not content of the stream,
// a note that names it is. It checks membership and room again and inserts the row; a row already there is left as
// it is.
//
// The file is saved when AddBlob is called. When AddBlob refuses it, the hash goes to released_blobs, outside the
// refused transaction, so that the cleanup asks whether any space holds that file and removes it if none does.
func (s *Store) AddBlob(ctx context.Context, token []byte, spaceID string, b cloud.BlobInfo, l cloud.Limits) error {
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		if err := contentMember(ctx, tx, p.UserID, spaceID); err != nil {
			return err
		}
		held, err := blobRoom(ctx, tx, spaceID, b.SHA256, b.Bytes, l)
		if err != nil || held {
			return err
		}
		_, err = tx.ExecContext(ctx, `INSERT INTO blobs(space_id,sha256,bytes,mime,created_by) VALUES($1,decode($2,'hex'),$3,$4,$5) ON CONFLICT DO NOTHING`,
			spaceID, b.SHA256, b.Bytes, b.Mime, p.UserID)
		return err
	})
	if err != nil {
		// Best effort: when even this fails, the file stays on the disk without a row.
		release, cancel := context.WithTimeout(context.WithoutCancel(ctx), 5*time.Second)
		defer cancel()
		_, _ = s.DB.ExecContext(release, `INSERT INTO released_blobs(sha256) VALUES(decode($1,'hex')) ON CONFLICT DO NOTHING`, b.SHA256)
	}
	return err
}

// contentMember is nil when the user may read and write the content of the space, and ErrNotFound otherwise: a
// space the caller is not in reads as one that does not exist.
func contentMember(ctx context.Context, tx *sql.Tx, userID, spaceID string) error {
	role, err := membership(ctx, tx, userID, spaceID)
	if err != nil {
		return err
	}
	if !cloud.Can(role, cloud.ActContent) {
		return cloud.ErrNotFound
	}
	return nil
}

// The images a note declares, as rows (space, hash) of what it is in: n is a note, e an element of a blobs column.
const declaredBy = `(SELECT 1 FROM notes n, jsonb_array_elements(n.blobs) e WHERE n.space_id=b.space_id AND left(e->>'file',64)=encode(b.sha256,'hex'))`
const declaredByVersions = `(SELECT 1 FROM note_versions v JOIN notes n ON n.id=v.note_id, jsonb_array_elements(v.blobs) e
 WHERE n.space_id=b.space_id AND left(e->>'file',64)=encode(b.sha256,'hex'))`

// UnusedBlobs is the first half of the cleanup cmd/api runs every hour. It deletes the rows of (space, hash) that
// no note alive in that space declares (notes.blobs) and no version of such a note either, and that are older
// than age: an image is uploaded before the note that names it, and a note in a device's trash can come back for
// as long as the trash keeps it, so age is longer than that (45 days). It returns the hashes that are left without
// any row in any space: their files can go. Those are the hashes of the rows it deleted, and the released ones
// (released_blobs): the rows of a deleted space, which went with it at once, and uploads refused their row.
//
// It holds the shared lock, so that it is ordered with the writes: a note that declares an image either commits
// before (and its image is used) or after (and finds it missing, and says so in its outcome).
func (s *Store) UnusedBlobs(ctx context.Context, age time.Duration) ([]string, error) {
	tx, err := s.locked(ctx)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()
	if _, err = tx.ExecContext(ctx, `WITH gone AS (DELETE FROM blobs b WHERE b.created_at<now()-$1::bigint*interval '1 microsecond'
AND NOT EXISTS`+declaredBy+` AND NOT EXISTS`+declaredByVersions+` RETURNING b.sha256)
INSERT INTO released_blobs(sha256) SELECT DISTINCT sha256 FROM gone ON CONFLICT DO NOTHING`, age.Microseconds()); err != nil {
		return nil, err
	}
	rows, err := tx.QueryContext(ctx, `DELETE FROM released_blobs r RETURNING encode(r.sha256,'hex'),EXISTS(SELECT 1 FROM blobs b WHERE b.sha256=r.sha256)`)
	if err != nil {
		return nil, err
	}
	free := []string{}
	for rows.Next() {
		var hash string
		var held bool
		if err = rows.Scan(&hash, &held); err != nil {
			rows.Close()
			return nil, err
		}
		if !held {
			free = append(free, hash)
		}
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return nil, err
	}
	return free, tx.Commit()
}

// BlobHeld reports whether any space holds the hash. The cleanup asks it again just before deleting a file, since
// an upload may have arrived after UnusedBlobs; and it deletes the file only then. An upload of the same hash that
// arrives between this answer and the deletion loses its file: its GET answers 404, and is logged.
func (s *Store) BlobHeld(ctx context.Context, sha256 string) (bool, error) {
	var held bool
	err := s.DB.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM blobs WHERE sha256=decode($1,'hex'))`, sha256).Scan(&held)
	return held, err
}

// missingBlobs returns, of the images refs declare, the hashes the space does not hold, in the order of refs; nil
// when it holds them all.
func missingBlobs(ctx context.Context, tx *sql.Tx, spaceID string, refs []cloud.BlobRef) ([]string, error) {
	var missing []string
	for _, ref := range refs {
		hash, ok := cloud.ValidBlobFile(ref.File)
		if !ok {
			continue
		}
		var held bool
		if err := tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM blobs WHERE space_id=$1 AND sha256=decode($2,'hex'))`, spaceID, hash).Scan(&held); err != nil {
			return nil, err
		}
		if !held {
			missing = append(missing, hash)
		}
	}
	return missing, nil
}

// copyBlobRefs makes the spaces the notes of st.moved arrived in hold the images their texts declare and the
// spaces they left hold: the file is the same one, and no client uploads anything again. It copies only from the
// space a note left, never from any other that has the same file. It skips what would not fit the destination's
// quota: those images then read as missing, like any other.
//
// sync.go calls it after the writes and before the spaces the request deletes go: a note moved out of a space the
// same request deletes takes its images along.
func copyBlobRefs(ctx context.Context, tx *sql.Tx, st *syncState) error {
	for _, m := range st.moved {
		var space, blobs string
		err := tx.QueryRowContext(ctx, `SELECT space_id::text,blobs::text FROM notes WHERE id=$1`, m.id).Scan(&space, &blobs)
		if errors.Is(err, sql.ErrNoRows) {
			continue // deleted later in the same request
		}
		if err != nil {
			return err
		}
		if space == m.from {
			continue
		}
		for _, ref := range blobsFrom(blobs) {
			hash, ok := cloud.ValidBlobFile(ref.File)
			if !ok {
				continue
			}
			var bytes int64
			var mime string
			var by sql.NullString
			err = tx.QueryRowContext(ctx, `SELECT bytes,mime,created_by::text FROM blobs WHERE space_id=$1 AND sha256=decode($2,'hex')`, m.from, hash).Scan(&bytes, &mime, &by)
			if errors.Is(err, sql.ErrNoRows) {
				continue
			}
			if err != nil {
				return err
			}
			held, err := blobRoom(ctx, tx, space, hash, bytes, st.limits)
			if errors.Is(err, cloud.ErrQuota) || held {
				continue
			}
			if err != nil {
				return err
			}
			if _, err = tx.ExecContext(ctx, `INSERT INTO blobs(space_id,sha256,bytes,mime,created_by) VALUES($1,decode($2,'hex'),$3,$4,$5::uuid) ON CONFLICT DO NOTHING`,
				space, hash, bytes, mime, by); err != nil {
				return err
			}
		}
	}
	return nil
}
