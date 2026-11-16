package postgres

import (
	"context"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The versions of a note's text, read and brought back (httpapi.VersionStore). Phase 3, migration 011. They are
// written by keepVersion (sync_notes.go), as a consequence of a synchronization.
//
// All three methods find the note alive in a space the caller is in, or answer ErrNotFound: a note that does not
// exist, one the caller can't see and one that was deleted read the same. A deleted note has no versions: they go
// with it.

// NoteVersions is a read (s.read): the versions newest first by saved_at, then by ID, without Body. AuthorID is
// the author's membership in the note's space today, empty when they left.
func (s *Store) NoteVersions(ctx context.Context, token []byte, noteID string) ([]cloud.NoteVersion, error) {
	return nil, cloud.ErrNotImplemented
}

// NoteVersion is a read: one version with its Body. A version of another note is ErrNotFound.
func (s *Store) NoteVersion(ctx context.Context, token []byte, noteID, versionID string) (cloud.NoteVersion, error) {
	return cloud.NoteVersion{}, cloud.ErrNotImplemented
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
// The version restored stays in the list. The note returned has its Text.
func (s *Store) RestoreNoteVersion(ctx context.Context, token []byte, noteID, versionID string) (cloud.Note, error) {
	return cloud.Note{}, cloud.ErrNotImplemented
}
