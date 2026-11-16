package blob

import (
	"context"
	"io"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Dir keeps the files under one directory (BLOB_DIR), a volume: the rest of the container stays read-only.
//
// Layout: <root>/<first two hex>/<next two hex>/<sha256>, so no directory grows without bound. A file is written
// to <root>/tmp/<random>, synced, and renamed into place: a reader never sees half a file, and a crash leaves only
// a temporary file, which NewDir removes at start.
type Dir struct {
	root string
}

// NewDir uses root, creating it and its tmp directory (mode 0700) when missing, and empties tmp. It fails when
// root is not a directory or can't be written.
func NewDir(root string) (*Dir, error) {
	return nil, cloud.ErrNotImplemented
}

func (d *Dir) Put(ctx context.Context, sha256 string, r io.Reader, max int64) (int64, error) {
	return 0, cloud.ErrNotImplemented
}

func (d *Dir) Open(ctx context.Context, sha256 string) (io.ReadSeekCloser, int64, error) {
	return nil, 0, cloud.ErrNotImplemented
}

func (d *Dir) Delete(ctx context.Context, sha256 string) error {
	return cloud.ErrNotImplemented
}
