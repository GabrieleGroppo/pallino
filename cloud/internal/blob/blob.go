// Package blob keeps the files of the images of notes. A file is named by the SHA-256 of its content, so it never
// changes and saving it twice is harmless. This package knows nothing of spaces, members or quotas: which space
// holds which image is in PostgreSQL (internal/postgres/blobs.go), and one file serves every space that holds it.
package blob

import (
	"context"
	"errors"
	"io"
)

// ErrNotFound: no file by that hash.
var ErrNotFound = errors.New("blob not found")

// Store keeps files by the hash of their content. Dir is the implementation on a directory; one on an
// S3-compatible store can come behind the same interface.
type Store interface {
	// Put saves what r gives under sha256 (lowercase hex) and returns its size. It reads at most max bytes, and
	// computes the hash while it writes: content longer than max is cloud.ErrTooLarge, content whose hash is not
	// sha256 is cloud.ErrHashMismatch, and in both cases nothing is left behind. A file already there is left as it
	// is, after checking what r gives all the same. Safe to call concurrently for the same hash.
	Put(ctx context.Context, sha256 string, r io.Reader, max int64) (int64, error)
	// Open returns the file and its size, or ErrNotFound. The caller closes it.
	Open(ctx context.Context, sha256 string) (io.ReadSeekCloser, int64, error)
	// Delete removes the file; one that isn't there is no error.
	Delete(ctx context.Context, sha256 string) error
}
