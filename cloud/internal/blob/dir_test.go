package blob

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// Phase 5: the directory of the images. These run on t.TempDir(), without PostgreSQL.

// content returns n random bytes and their SHA-256.
func content(t *testing.T, n int) ([]byte, string) {
	t.Helper()
	b := make([]byte, n)
	if _, err := rand.Read(b); err != nil {
		t.Fatal(err)
	}
	sum := sha256.Sum256(b)
	return b, hex.EncodeToString(sum[:])
}

// files lists the regular files under root, relative to it.
func files(t *testing.T, root string) []string {
	t.Helper()
	var out []string
	err := filepath.WalkDir(root, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if !d.IsDir() {
			rel, _ := filepath.Rel(root, path)
			out = append(out, rel)
		}
		return nil
	})
	if err != nil {
		t.Fatal(err)
	}
	return out
}

func newDir(t *testing.T) (*Dir, string) {
	t.Helper()
	root := filepath.Join(t.TempDir(), "blobs")
	d, err := NewDir(root)
	if err != nil {
		t.Fatal(err)
	}
	return d, root
}

// Put saves a file under its hash and Open gives it back.
//
//   - Put of 1 KiB under its SHA-256 returns 1024; Open returns the same bytes and size; the file is at
//     <root>/<2 hex>/<2 hex>/<sha256>, and <root>/tmp is empty.
//   - Put of the same content again returns 1024 and leaves one file.
//   - Open of a hash nobody saved is ErrNotFound; Delete of it is no error; after Delete, Open is ErrNotFound.
func TestDirSavesAndGivesBack(t *testing.T) {
	ctx := context.Background()
	d, root := newDir(t)
	b, sha := content(t, 1024)
	for range 2 {
		n, err := d.Put(ctx, sha, bytes.NewReader(b), 1<<20)
		if err != nil || n != 1024 {
			t.Fatalf("Put = %d, %v", n, err)
		}
		if got := files(t, root); len(got) != 1 || got[0] != filepath.Join(sha[:2], sha[2:4], sha) {
			t.Fatalf("files under the root: %v", got)
		}
	}
	f, size, err := d.Open(ctx, sha)
	if err != nil || size != 1024 {
		t.Fatalf("Open = %d, %v", size, err)
	}
	back, err := io.ReadAll(f)
	f.Close()
	if err != nil || !bytes.Equal(back, b) {
		t.Fatalf("Open gave other bytes: %v", err)
	}
	_, nobody := content(t, 10)
	if _, _, err = d.Open(ctx, nobody); !errors.Is(err, ErrNotFound) {
		t.Fatalf("Open of a hash nobody saved: %v", err)
	}
	if err = d.Delete(ctx, nobody); err != nil {
		t.Fatalf("Delete of a hash nobody saved: %v", err)
	}
	if err = d.Delete(ctx, sha); err != nil {
		t.Fatal(err)
	}
	if _, _, err = d.Open(ctx, sha); !errors.Is(err, ErrNotFound) {
		t.Fatalf("Open after Delete: %v", err)
	}
}

// failing gives some bytes and then fails.
type failing struct {
	left int
	err  error
}

func (f *failing) Read(p []byte) (int, error) {
	if f.left == 0 {
		return 0, f.err
	}
	n := min(len(p), f.left)
	f.left -= n
	return n, nil
}

// cancelling gives its data 1000 bytes at a time, and cancels its context at the second read.
type cancelling struct {
	data   []byte
	cancel func()
	reads  int
}

func (c *cancelling) Read(p []byte) (int, error) {
	if c.reads++; c.reads == 2 {
		c.cancel()
	}
	if len(c.data) == 0 {
		return 0, io.EOF
	}
	n := copy(p, c.data[:min(len(c.data), 1000)])
	c.data = c.data[n:]
	return n, nil
}

// counting counts what is read through it.
type counting struct {
	r    io.Reader
	read int64
}

func (c *counting) Read(p []byte) (int, error) {
	n, err := c.r.Read(p)
	c.read += int64(n)
	return n, err
}

// Put leaves nothing behind when it refuses.
//
//   - Content whose hash is not the one given: cloud.ErrHashMismatch; nothing under root but the empty tmp.
//   - Content one byte longer than max: cloud.ErrTooLarge, without reading the rest of the reader.
//   - A reader that fails halfway, or a cancelled context: that error, and nothing left.
//   - A hash that is not 64 lowercase hex ("../x", uppercase): refused before touching the disk.
func TestDirRefusesAndLeavesNothing(t *testing.T) {
	ctx := context.Background()
	d, root := newDir(t)
	nothing := func(what string) {
		t.Helper()
		if got := files(t, root); len(got) != 0 {
			t.Fatalf("%s left %v", what, got)
		}
		if entries, err := os.ReadDir(filepath.Join(root, "tmp")); err != nil || len(entries) != 0 {
			t.Fatalf("%s: tmp is %v, %v", what, entries, err)
		}
	}
	b, sha := content(t, 4096)
	_, other := content(t, 4096)
	if _, err := d.Put(ctx, other, bytes.NewReader(b), 1<<20); !errors.Is(err, cloud.ErrHashMismatch) {
		t.Fatalf("content of another hash: %v", err)
	}
	nothing("a hash mismatch")

	big, bigSHA := content(t, 1<<20)
	reader := &counting{r: bytes.NewReader(big)}
	if _, err := d.Put(ctx, bigSHA, reader, 1023); !errors.Is(err, cloud.ErrTooLarge) {
		t.Fatalf("content past max: %v", err)
	}
	if reader.read > 1024 {
		t.Fatalf("%d bytes read for a max of 1023", reader.read)
	}
	if _, err := d.Put(ctx, sha, bytes.NewReader(b), int64(len(b))-1); !errors.Is(err, cloud.ErrTooLarge) {
		t.Fatalf("content one byte past max: %v", err)
	}
	nothing("too large")

	broken := errors.New("connection reset")
	if _, err := d.Put(ctx, sha, &failing{left: 2048, err: broken}, 1<<20); !errors.Is(err, broken) {
		t.Fatalf("a reader that fails: %v", err)
	}
	nothing("a reader that fails")
	cancelled, cancel := context.WithCancel(ctx)
	cancel()
	if _, err := d.Put(cancelled, sha, bytes.NewReader(b), 1<<20); !errors.Is(err, context.Canceled) {
		t.Fatalf("a cancelled context: %v", err)
	}
	// A context cancelled while the content is read.
	halfway, stop := context.WithCancel(ctx)
	if _, err := d.Put(halfway, sha, &cancelling{data: b, cancel: stop}, 1<<20); !errors.Is(err, context.Canceled) {
		t.Fatalf("a context cancelled halfway: %v", err)
	}
	nothing("a cancelled context")

	for _, bad := range []string{"../x", strings.ToUpper(sha), sha[:63], sha + "0", "../../" + sha[6:], ""} {
		if _, err := d.Put(ctx, bad, bytes.NewReader(b), 1<<20); err == nil {
			t.Fatalf("hash %q accepted", bad)
		}
		if _, _, err := d.Open(ctx, bad); !errors.Is(err, ErrNotFound) {
			t.Fatalf("Open of %q: %v", bad, err)
		}
	}
	nothing("a hash that is not one")
}

// Put is safe for the same hash from several goroutines: 16 at once all succeed, one file is left, and a reader
// in Open during those writes never sees a partial file (run with -race).
func TestDirConcurrentPut(t *testing.T) {
	ctx := context.Background()
	d, root := newDir(t)
	b, sha := content(t, 256<<10)
	var writers sync.WaitGroup
	done := make(chan struct{})
	readerErr := make(chan error, 1)
	go func() {
		defer close(readerErr)
		for {
			select {
			case <-done:
				return
			default:
			}
			f, size, err := d.Open(ctx, sha)
			if errors.Is(err, ErrNotFound) {
				continue
			}
			if err != nil {
				readerErr <- err
				return
			}
			got, err := io.ReadAll(f)
			f.Close()
			if err != nil || size != int64(len(b)) || !bytes.Equal(got, b) {
				readerErr <- errors.New("a reader saw a partial file")
				return
			}
		}
	}()
	errs := make(chan error, 16)
	for range 16 {
		writers.Add(1)
		go func() {
			defer writers.Done()
			n, err := d.Put(ctx, sha, bytes.NewReader(b), 1<<20)
			if err == nil && n != int64(len(b)) {
				err = errors.New("a short Put")
			}
			errs <- err
		}()
	}
	writers.Wait()
	close(done)
	close(errs)
	for err := range errs {
		if err != nil {
			t.Fatal(err)
		}
	}
	if err := <-readerErr; err != nil {
		t.Fatal(err)
	}
	if got := files(t, root); len(got) != 1 {
		t.Fatalf("files left: %v", got)
	}
}

// NewDir prepares the directory.
//
//   - A root that does not exist is created, with tmp inside, both mode 0700.
//   - Files left in tmp by a crash are removed; files in place are kept.
//   - A root that is a file, or can't be written, is an error.
func TestNewDir(t *testing.T) {
	ctx := context.Background()
	root := filepath.Join(t.TempDir(), "a", "blobs")
	d, err := NewDir(root)
	if err != nil {
		t.Fatal(err)
	}
	for _, dir := range []string{root, filepath.Join(root, "tmp")} {
		info, err := os.Stat(dir)
		if err != nil || !info.IsDir() || info.Mode().Perm() != 0o700 {
			t.Fatalf("%s: %v %v", dir, info.Mode(), err)
		}
	}
	b, sha := content(t, 100)
	if _, err = d.Put(ctx, sha, bytes.NewReader(b), 1<<20); err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(root, "tmp", "put-123"), []byte("half"), 0o600); err != nil {
		t.Fatal(err)
	}
	if err = os.MkdirAll(filepath.Join(root, "tmp", "left", "behind"), 0o700); err != nil {
		t.Fatal(err)
	}
	if d, err = NewDir(root); err != nil {
		t.Fatal(err)
	}
	if entries, err := os.ReadDir(filepath.Join(root, "tmp")); err != nil || len(entries) != 0 {
		t.Fatalf("tmp after a restart: %v %v", entries, err)
	}
	if f, _, err := d.Open(ctx, sha); err != nil {
		t.Fatalf("a file in place is gone: %v", err)
	} else {
		f.Close()
	}

	file := filepath.Join(t.TempDir(), "file")
	if err = os.WriteFile(file, []byte("x"), 0o600); err != nil {
		t.Fatal(err)
	}
	if _, err = NewDir(file); err == nil {
		t.Fatal("a root that is a file was accepted")
	}
	if _, err = NewDir(filepath.Join(file, "below")); err == nil {
		t.Fatal("a root below a file was accepted")
	}
	if _, err = NewDir(""); err == nil {
		t.Fatal("an empty root was accepted")
	}
	if os.Geteuid() == 0 {
		// Permissions do not stop root: the case of a directory that can't be written is left to other users.
		t.Log("running as root: a directory that can't be written is not tried")
		return
	}
	locked := filepath.Join(t.TempDir(), "locked")
	if err = os.Mkdir(locked, 0o500); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { os.Chmod(locked, 0o700) })
	if _, err = NewDir(locked); err == nil {
		t.Fatal("a root that can't be written was accepted")
	}
	writable := filepath.Join(t.TempDir(), "writable")
	if _, err = NewDir(writable); err != nil {
		t.Fatal(err)
	}
	if err = os.Chmod(filepath.Join(writable, "tmp"), 0o500); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { os.Chmod(filepath.Join(writable, "tmp"), 0o700) })
	if _, err = NewDir(writable); err == nil {
		t.Fatal("a root whose tmp can't be written was accepted")
	}
}
