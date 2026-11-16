package postgres

import (
	"context"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Which space holds which image (httpapi.BlobIndex). Phase 5, migration 013. The files are in a blob.Store; this
// is their index: table blobs, one row per (space, hash). The same file can be held by several spaces, and no
// client can tell: a space that does not hold an image answers 404 even when the file is on the disk.

// Blob is a read (s.read). ErrNotFound when the caller is not in the space or the space has no such row.
func (s *Store) Blob(ctx context.Context, token []byte, spaceID, sha256 string) (cloud.BlobInfo, error) {
	return cloud.BlobInfo{}, cloud.ErrNotImplemented
}

// BlobRoom is a read. held when the row is there. Otherwise ErrQuota when the sum of the space's rows plus bytes
// would pass Limits.SpaceBlobBytes.
func (s *Store) BlobRoom(ctx context.Context, token []byte, spaceID, sha256 string, bytes int64) (bool, error) {
	return false, cloud.ErrNotImplemented
}

// AddBlob is a write (s.write) that takes no revision and touches nobody: an image is not content of the stream,
// a note that names it is. It checks membership and room again and inserts the row; a row already there is left as
// it is.
func (s *Store) AddBlob(ctx context.Context, token []byte, spaceID string, b cloud.BlobInfo) error {
	return cloud.ErrNotImplemented
}

// UnusedBlobs is the first half of the cleanup cmd/api runs every hour. It deletes the rows of (space, hash) that
// no note alive in that space declares (notes.blobs) and no version of such a note either, and that are older
// than age: an image is uploaded before the note that names it, and a note in a device's trash can come back for
// as long as the trash keeps it, so age is longer than that (45 days). It returns the hashes that are left without
// any row in any space: their files can go.
func (s *Store) UnusedBlobs(ctx context.Context, age time.Duration) ([]string, error) {
	return nil, cloud.ErrNotImplemented
}

// BlobHeld reports whether any space holds the hash. The cleanup asks it again just before deleting a file, since
// an upload may have arrived after UnusedBlobs; and it deletes the file only then.
func (s *Store) BlobHeld(ctx context.Context, sha256 string) (bool, error) {
	return false, cloud.ErrNotImplemented
}
