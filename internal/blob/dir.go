package blob

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"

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
	if root == "" {
		return nil, errors.New("blob directory not set")
	}
	d := &Dir{root: filepath.Clean(root)}
	if err := os.MkdirAll(d.root, 0o700); err != nil {
		return nil, fmt.Errorf("blob directory: %w", err)
	}
	if info, err := os.Stat(d.root); err != nil || !info.IsDir() {
		return nil, fmt.Errorf("blob directory %s is not a directory", d.root)
	}
	if err := os.MkdirAll(d.tmp(), 0o700); err != nil {
		return nil, fmt.Errorf("blob directory: %w", err)
	}
	// What a crash left half written.
	entries, err := os.ReadDir(d.tmp())
	if err != nil {
		return nil, fmt.Errorf("blob directory: %w", err)
	}
	for _, e := range entries {
		if err = os.RemoveAll(filepath.Join(d.tmp(), e.Name())); err != nil {
			return nil, fmt.Errorf("blob directory: %w", err)
		}
	}
	// It can be written: a file goes in tmp and out again.
	probe, err := os.CreateTemp(d.tmp(), "probe-*")
	if err != nil {
		return nil, fmt.Errorf("blob directory %s can't be written: %w", d.root, err)
	}
	probe.Close()
	if err = os.Remove(probe.Name()); err != nil {
		return nil, fmt.Errorf("blob directory: %w", err)
	}
	return d, nil
}

func (d *Dir) tmp() string { return filepath.Join(d.root, "tmp") }

// path is where the file of a hash lives; ok is false for what is not 64 lowercase hex, which never reaches the
// disk.
func (d *Dir) path(sha string) (string, bool) {
	if len(sha) != 64 {
		return "", false
	}
	for _, c := range sha {
		if (c < '0' || c > '9') && (c < 'a' || c > 'f') {
			return "", false
		}
	}
	return filepath.Join(d.root, sha[:2], sha[2:4], sha), true
}

func (d *Dir) Put(ctx context.Context, sha string, r io.Reader, max int64) (int64, error) {
	target, ok := d.path(sha)
	if !ok {
		return 0, cloud.ErrInvalid
	}
	if err := ctx.Err(); err != nil {
		return 0, err
	}
	f, err := os.CreateTemp(d.tmp(), "put-*")
	if err != nil {
		return 0, err
	}
	saved := false
	defer func() {
		if !saved {
			f.Close()
			os.Remove(f.Name())
		}
	}()
	h := sha256.New()
	// One byte past max tells content that is too long, without reading the rest of it.
	n, err := io.Copy(io.MultiWriter(f, h), io.LimitReader(contextReader{ctx, r}, max+1))
	switch {
	case err != nil:
		return 0, err
	case n > max:
		return 0, cloud.ErrTooLarge
	case hex.EncodeToString(h.Sum(nil)) != sha:
		return 0, cloud.ErrHashMismatch
	}
	if err = f.Sync(); err != nil {
		return 0, err
	}
	if err = f.Close(); err != nil {
		return 0, err
	}
	if info, err := os.Stat(target); err == nil && info.Size() == n {
		// The file is there already, and what r gave is the same: it is left as it is.
		os.Remove(f.Name())
		saved = true
		return n, nil
	}
	if err = os.MkdirAll(filepath.Dir(target), 0o700); err != nil {
		return 0, err
	}
	if err = os.Rename(f.Name(), target); err != nil {
		return 0, err
	}
	saved = true
	if dir, err := os.Open(filepath.Dir(target)); err == nil {
		_ = dir.Sync()
		dir.Close()
	}
	return n, nil
}

func (d *Dir) Open(ctx context.Context, sha string) (io.ReadSeekCloser, int64, error) {
	target, ok := d.path(sha)
	if !ok {
		return nil, 0, ErrNotFound
	}
	f, err := os.Open(target)
	if errors.Is(err, fs.ErrNotExist) {
		return nil, 0, ErrNotFound
	}
	if err != nil {
		return nil, 0, err
	}
	info, err := f.Stat()
	if err != nil {
		f.Close()
		return nil, 0, err
	}
	return f, info.Size(), nil
}

func (d *Dir) Delete(ctx context.Context, sha string) error {
	target, ok := d.path(sha)
	if !ok {
		return nil
	}
	if err := os.Remove(target); err != nil && !errors.Is(err, fs.ErrNotExist) {
		return err
	}
	return nil
}

// contextReader stops reading when its context is done: an upload whose request is cancelled leaves nothing.
type contextReader struct {
	ctx context.Context
	r   io.Reader
}

func (c contextReader) Read(p []byte) (int, error) {
	if err := c.ctx.Err(); err != nil {
		return 0, err
	}
	return c.r.Read(p)
}
