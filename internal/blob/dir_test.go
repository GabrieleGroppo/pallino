package blob

import "testing"

// Phase 5: the directory of the images. These run on t.TempDir(), without PostgreSQL.

func phase(t *testing.T, n int) {
	t.Helper()
	t.Skipf("phase %d of docs/IMPLEMENTING.md is not implemented", n)
}

// Put saves a file under its hash and Open gives it back.
//
//   - Put of 1 KiB under its SHA-256 returns 1024; Open returns the same bytes and size; the file is at
//     <root>/<2 hex>/<2 hex>/<sha256>, and <root>/tmp is empty.
//   - Put of the same content again returns 1024 and leaves one file.
//   - Open of a hash nobody saved is ErrNotFound; Delete of it is no error; after Delete, Open is ErrNotFound.
func TestDirSavesAndGivesBack(t *testing.T) { phase(t, 5) }

// Put leaves nothing behind when it refuses.
//
//   - Content whose hash is not the one given: cloud.ErrHashMismatch; nothing under root but the empty tmp.
//   - Content one byte longer than max: cloud.ErrTooLarge, without reading the rest of the reader.
//   - A reader that fails halfway, or a cancelled context: that error, and nothing left.
//   - A hash that is not 64 lowercase hex ("../x", uppercase): refused before touching the disk.
func TestDirRefusesAndLeavesNothing(t *testing.T) { phase(t, 5) }

// Put is safe for the same hash from several goroutines: 16 at once all succeed, one file is left, and a reader
// in Open during those writes never sees a partial file (run with -race).
func TestDirConcurrentPut(t *testing.T) { phase(t, 5) }

// NewDir prepares the directory.
//
//   - A root that does not exist is created, with tmp inside, both mode 0700.
//   - Files left in tmp by a crash are removed; files in place are kept.
//   - A root that is a file, or can't be written, is an error.
func TestNewDir(t *testing.T) { phase(t, 5) }
