package httpapi_test

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/sha256"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"image"
	"image/color"
	"image/gif"
	"image/jpeg"
	"image/png"
	"io"
	"io/fs"
	"net/http"
	"path/filepath"
	"slices"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/blob"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
)

// Phase 5: the images of notes. A file named by the SHA-256 of its content, held by a space, uploaded and
// downloaded by its members outside the round of sync.
//
// The servers of these tests are made with newFixtureWith, giving Options.Blobs a blob.Dir on t.TempDir(). The
// images are a few bytes with the right first bytes for their type (a 1x1 WebP, PNG, JPEG, GIF).

// An image goes up and comes down.
//
//   - PUT /v1/spaces/{space}/blobs/{sha256} with Content-Type image/webp and the file: 204, no body.
//   - GET: 200, the same bytes, Content-Type image/webp, Content-Length, ETag "<sha256>" in quotes, and
//     Cache-Control "private, max-age=31536000, immutable" (not the no-store of the other routes).
//   - HEAD: the same headers, no body. GET with If-None-Match of that ETag: 304. A Range request: 206.
//   - PUT again, the same or by another member: 204, and the space's usage does not grow.
//   - The same for PNG, JPEG and GIF.
func TestImageGoesUpAndComesDown(t *testing.T) {
	f, _, _ := imageFixture(t, nil)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	for i, kind := range []string{"image/webp", "image/png", "image/jpeg", "image/gif"} {
		img := anImage(t, kind, i)
		sha := hashOf(img)
		if r := f.putImage(owner, space, sha, kind, img); r.status != 204 || len(r.body) != 0 {
			t.Fatalf("%s: PUT answered %d %q", kind, r.status, r.body)
		}
		get := f.image("GET", owner, space, sha, nil)
		h := get.header
		if get.status != 200 || !bytes.Equal(get.body, img) || h.Get("Content-Type") != kind || h.Get("Content-Length") != strconv.Itoa(len(img)) ||
			h.Get("ETag") != `"`+sha+`"` || h.Get("Cache-Control") != "private, max-age=31536000, immutable" {
			t.Fatalf("%s: GET answered %d %v", kind, get.status, h)
		}
		head := f.image("HEAD", owner, space, sha, nil)
		for _, name := range []string{"Content-Type", "Content-Length", "ETag", "Cache-Control"} {
			if head.header.Get(name) != h.Get(name) {
				t.Fatalf("%s: HEAD %s = %q, GET %q", kind, name, head.header.Get(name), h.Get(name))
			}
		}
		if head.status != 200 || len(head.body) != 0 {
			t.Fatalf("%s: HEAD answered %d with %d bytes", kind, head.status, len(head.body))
		}
		if r := f.image("GET", owner, space, sha, map[string]string{"If-None-Match": `"` + sha + `"`}); r.status != 304 || len(r.body) != 0 {
			t.Fatalf("%s: If-None-Match answered %d", kind, r.status)
		}
		if r := f.image("GET", member, space, sha, map[string]string{"Range": "bytes=0-3"}); r.status != 206 || !bytes.Equal(r.body, img[:4]) {
			t.Fatalf("%s: a range answered %d %q", kind, r.status, r.body)
		}
		used := f.used(space)
		for _, token := range []string{owner, member} {
			if r := f.putImage(token, space, sha, kind, img); r.status != 204 {
				t.Fatalf("%s: PUT again answered %d %s", kind, r.status, r.body)
			}
		}
		if again := f.used(space); again != used {
			t.Fatalf("%s: the space's usage grew from %d to %d", kind, used, again)
		}
	}
	if c := parse[capabilitiesJSON](t, f.call("GET", "/v1/capabilities", nil, "", 200)); c.Sync.Blobs == nil || !*c.Sync.Blobs {
		t.Fatalf("a server with a place for images does not say so: %+v", c.Sync)
	}
}

// The server checks what it is given.
//
//   - A body whose SHA-256 is not the one in the path: 400 hash_mismatch; GET is then 404 and no file is left in
//     the directory, not even a temporary one.
//   - Content-Type text/plain, or missing: 415 unsupported_media_type. Content-Type image/png with the bytes of a
//     WebP, or of an HTML page: 415.
//   - A Content-Length past Limits.BlobBytes: 413 blob_too_large, without reading the body. A chunked upload
//     with no length: 411 length_required.
//   - A path hash of 63 characters, uppercase, or not hex; a space that is not a UUID: 400 invalid_input.
//   - No token: 401.
func TestImageIsChecked(t *testing.T) {
	f, root, _ := imageFixture(t, nil)
	_, a := f.account("owner")
	token := a.AccessToken
	space := f.space(token, "Images").ID
	img, other := anImage(t, "image/png", 0), anImage(t, "image/png", 1)
	sha := hashOf(img)
	code := func(r imageAnswer) string {
		t.Helper()
		var e struct {
			Error struct{ Code string } `json:"error"`
		}
		_ = json.Unmarshal(r.body, &e)
		return e.Error.Code
	}
	if r := f.putImage(token, space, sha, "image/png", other); r.status != 400 || code(r) != "hash_mismatch" {
		t.Fatalf("a body of another hash: %d %s", r.status, r.body)
	}
	if r := f.image("GET", token, space, sha, nil); r.status != 404 {
		t.Fatalf("GET after a hash mismatch: %d", r.status)
	}
	if left := filesUnder(t, root); len(left) != 0 {
		t.Fatalf("a refused upload left %v", left)
	}

	webp := anImage(t, "image/webp", 0)
	html := []byte("<!doctype html><html><body>not an image</body></html>")
	for _, c := range []struct {
		name, kind string
		body       []byte
	}{
		{"text/plain", "text/plain", img},
		{"no Content-Type", "", img},
		{"a WebP as PNG", "image/png", webp},
		{"an HTML page as PNG", "image/png", html},
		{"an image type that is not one of ours", "image/svg+xml", img},
	} {
		if r := f.putImage(token, space, hashOf(c.body), c.kind, c.body); r.status != 415 || code(r) != "unsupported_media_type" {
			t.Fatalf("%s: %d %s", c.name, r.status, r.body)
		}
	}

	// A length past the limit is refused before the body is read: the body here never ends.
	pr, pw := io.Pipe()
	defer pw.Close()
	go pw.Write(img)
	req := f.imageRequest("PUT", token, space, sha, pr)
	req.Header.Set("Content-Type", "image/png")
	req.ContentLength = cloud.DefaultLimits.BlobBytes + 1
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	if r := f.send(req.WithContext(ctx)); r.status != 413 || code(r) != "blob_too_large" {
		t.Fatalf("a length past the limit: %d %s", r.status, r.body)
	}
	chunked := f.imageRequest("PUT", token, space, sha, io.MultiReader(bytes.NewReader(img)))
	chunked.Header.Set("Content-Type", "image/png")
	chunked.ContentLength = -1
	if r := f.send(chunked); r.status != 411 || code(r) != "length_required" {
		t.Fatalf("a chunked upload: %d %s", r.status, r.body)
	}

	for _, path := range []string{
		"/v1/spaces/" + space + "/blobs/" + sha[:63],
		"/v1/spaces/" + space + "/blobs/" + strings.ToUpper(sha),
		"/v1/spaces/" + space + "/blobs/" + strings.Repeat("g", 64),
		"/v1/spaces/not-a-uuid/blobs/" + sha,
	} {
		for _, method := range []string{"PUT", "GET"} {
			req := f.rawRequest(method, path, token, bytes.NewReader(img))
			req.Header.Set("Content-Type", "image/png")
			if r := f.send(req); r.status != 400 || code(r) != "invalid_input" {
				t.Fatalf("%s %s: %d %s", method, path, r.status, r.body)
			}
		}
	}
	if r := f.putImage("", space, sha, "image/png", img); r.status != 401 {
		t.Fatalf("PUT without a token: %d", r.status)
	}
	if r := f.image("GET", "", space, sha, nil); r.status != 401 {
		t.Fatalf("GET without a token: %d", r.status)
	}
	if r := f.putImage(token, space, sha, "image/png", img); r.status != 204 {
		t.Fatalf("the right upload after all that: %d %s", r.status, r.body)
	}
}

// An image belongs to a space, and a file on the disk gives no access to it.
//
// The owner uploads an image to a shared space.
//   - The member gets it. An outsider: 404, on GET, HEAD and PUT alike.
//   - The owner asks for the same hash in ANOTHER space of its own: 404, though the file is there.
//   - Uploading it to that other space: 204, and then it is there too; the directory still has one file.
//   - A member who was removed: 404.
func TestImageBelongsToTheSpace(t *testing.T) {
	f, root, _ := imageFixture(t, nil)
	space, tokens := f.shared("owner", "member", "removed")
	owner, member, removed := tokens[0], tokens[1], tokens[2]
	_, outsider := f.account("outsider")
	img := anImage(t, "image/gif", 0)
	sha := hashOf(img)
	if r := f.putImage(owner, space, sha, "image/gif", img); r.status != 204 {
		t.Fatalf("the owner's upload: %d %s", r.status, r.body)
	}
	if r := f.image("GET", member, space, sha, nil); r.status != 200 || !bytes.Equal(r.body, img) {
		t.Fatalf("the member's download: %d", r.status)
	}
	for _, method := range []string{"GET", "HEAD"} {
		if r := f.image(method, outsider.AccessToken, space, sha, nil); r.status != 404 {
			t.Fatalf("an outsider's %s: %d", method, r.status)
		}
	}
	if r := f.putImage(outsider.AccessToken, space, sha, "image/gif", img); r.status != 404 {
		t.Fatalf("an outsider's PUT: %d", r.status)
	}
	mine := f.space(owner, "Mine").ID
	if r := f.image("GET", owner, mine, sha, nil); r.status != 404 {
		t.Fatalf("the same hash in another space of the owner: %d", r.status)
	}
	if r := f.putImage(owner, mine, sha, "image/gif", img); r.status != 204 {
		t.Fatalf("uploading it to the other space: %d", r.status)
	}
	if r := f.image("GET", owner, mine, sha, nil); r.status != 200 {
		t.Fatalf("after uploading it to the other space: %d", r.status)
	}
	if files := filesUnder(t, root); len(files) != 1 {
		t.Fatalf("one image in two spaces is %v on the disk", files)
	}
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(removed, space), nil, owner, 204)
	if r := f.image("GET", removed, space, sha, nil); r.status != 404 {
		t.Fatalf("a removed member's download: %d", r.status)
	}
}

// A space has room for Limits.SpaceBlobBytes of images.
//
// Limits.SpaceBlobBytes = the size of two test images.
//   - A third image: 413 quota_exceeded, and nothing is saved.
//   - One of the two again: 204 (it is held; nothing is added).
//   - Another space of the same account has its own room.
func TestSpaceHasRoomForItsImages(t *testing.T) {
	one, two, three := anImage(t, "image/png", 0), anImage(t, "image/png", 1), anImage(t, "image/png", 2)
	f, root, _ := imageFixture(t, func(o *httpapi.Options) { o.Limits.SpaceBlobBytes = int64(len(one) + len(two)) })
	_, a := f.account("owner")
	token := a.AccessToken
	space := f.space(token, "Images").ID
	for _, img := range [][]byte{one, two} {
		if r := f.putImage(token, space, hashOf(img), "image/png", img); r.status != 204 {
			t.Fatalf("an image that fits: %d %s", r.status, r.body)
		}
	}
	if r := f.putImage(token, space, hashOf(three), "image/png", three); r.status != 413 || !strings.Contains(string(r.body), "quota_exceeded") {
		t.Fatalf("a third image: %d %s", r.status, r.body)
	}
	if r := f.image("GET", token, space, hashOf(three), nil); r.status != 404 {
		t.Fatalf("the image past the room was saved: %d", r.status)
	}
	if files := filesUnder(t, root); len(files) != 2 {
		t.Fatalf("files on the disk: %v", files)
	}
	if r := f.putImage(token, space, hashOf(one), "image/png", one); r.status != 204 {
		t.Fatalf("an image the space holds, again: %d %s", r.status, r.body)
	}
	other := f.space(token, "Other").ID
	if r := f.putImage(token, other, hashOf(three), "image/png", three); r.status != 204 {
		t.Fatalf("another space's room: %d %s", r.status, r.body)
	}
}

// A note says which images it uses, and the server says which it does not have.
//
// A note whose text declares two images in `blobs`; only the first was uploaded.
//   - The note's outcome is "settled" with missing_blobs = [the second's hash]: the note is saved all the same.
//   - After uploading the second, sending the note again (unchanged): no missing_blobs, and no new revision.
//   - Another device receives the note with both in text.blobs, with file, w, h and bytes as sent: it downloads
//     each from the note's space, and shows a placeholder for one that answers 404.
func TestNoteSaysWhichImagesAreMissing(t *testing.T) {
	f, _, _ := imageFixture(t, nil)
	_, a := f.account("owner")
	token := a.AccessToken
	other := f.device("owner")
	space := f.space(token, "Notes").ID
	first, second := anImage(t, "image/webp", 0), anImage(t, "image/jpeg", 1)
	if r := f.putImage(token, space, hashOf(first), "image/webp", first); r.status != 204 {
		t.Fatalf("the first image: %d %s", r.status, r.body)
	}
	n := aNote(space, "With images", "![](img/"+hashOf(first)+".webp)\n![](img/"+hashOf(second)+".jpg)\n")
	n.Text.Blobs = []blobRefWire{
		{File: hashOf(first) + ".webp", W: 1, H: 1, Bytes: int64(len(first))},
		{File: hashOf(second) + ".jpg", W: 2, H: 1, Bytes: int64(len(second))},
	}
	r := f.round(token, roundWire{Notes: []noteWire{n}})
	o := r.Outcomes[0]
	if o.Code != "settled" || o.Note == nil || !slices.Equal(o.MissingBlobs, []string{hashOf(second)}) {
		t.Fatalf("the note's outcome: %+v", o)
	}
	down := f.pull(other, 0).Notes
	if len(down) != 1 || down[0].Text == nil || !slices.Equal(down[0].Text.Blobs, n.Text.Blobs) {
		t.Fatalf("the other device received: %+v", down)
	}
	if g := f.image("GET", other, down[0].Space, hashOf(first), nil); g.status != 200 || !bytes.Equal(g.body, first) {
		t.Fatalf("the first image from the other device: %d", g.status)
	}
	if g := f.image("GET", other, down[0].Space, hashOf(second), nil); g.status != 404 {
		t.Fatalf("the missing image from the other device: %d", g.status)
	}
	if p := f.putImage(token, space, hashOf(second), "image/jpeg", second); p.status != 204 {
		t.Fatalf("the second image: %d %s", p.status, p.body)
	}
	again := f.round(token, roundWire{Notes: []noteWire{n}})
	if o := again.Outcomes[0]; o.Code != "settled" || len(o.MissingBlobs) != 0 || o.Note == nil || o.Note.Revision != r.Outcomes[0].Note.Revision || again.Revision != r.Revision {
		t.Fatalf("the note sent again: %+v", o)
	}
	if g := f.image("GET", other, down[0].Space, hashOf(second), nil); g.status != 200 {
		t.Fatalf("the second image once uploaded: %d", g.status)
	}
}

// A note that changes space takes its images along.
//
// A note with an image in space A is moved to space B of the same account, alone or with its project.
//   - The image is served from B, without anyone uploading it again; it is still served from A.
//   - With B's room full, the note moves all the same, and its outcome lists the image in missing_blobs.
func TestNoteMovingTakesItsImages(t *testing.T) {
	alone, withProject, late := anImage(t, "image/png", 0), anImage(t, "image/gif", 1), anImage(t, "image/webp", 2)
	filler := noise(t, 64)
	room := int64(len(filler) + len(late) - 1)
	f, _, _ := imageFixture(t, func(o *httpapi.Options) { o.Limits.SpaceBlobBytes = room })
	_, a := f.account("owner")
	token := a.AccessToken
	spaceA, spaceB, spaceC, full := f.space(token, "A").ID, f.space(token, "B").ID, f.space(token, "C").ID, f.space(token, "Full").ID
	for _, img := range []struct {
		body []byte
		kind string
	}{{alone, "image/png"}, {withProject, "image/gif"}, {late, "image/webp"}} {
		if r := f.putImage(token, spaceA, hashOf(img.body), img.kind, img.body); r.status != 204 {
			t.Fatalf("an image of A: %d %s", r.status, r.body)
		}
	}
	if r := f.putImage(token, full, hashOf(filler), "image/png", filler); r.status != 204 {
		t.Fatalf("the filler: %d %s", r.status, r.body)
	}
	withImage := func(title string, img []byte, ext string) noteWire {
		n := aNote(spaceA, title, "![](img/"+hashOf(img)+"."+ext+")")
		n.Text.Blobs = []blobRefWire{{File: hashOf(img) + "." + ext, W: 1, H: 1, Bytes: int64(len(img))}}
		return n
	}
	project := projectWire{ID: newUUID(), Space: spaceA, Name: "Project", At: past(time.Minute)}
	n1, n2, n3 := withImage("Alone", alone, "png"), withImage("In the project", withProject, "gif"), withImage("Late", late, "webp")
	n2.Project = ref(project.ID)
	r := f.round(token, roundWire{Projects: []projectWire{project}, Notes: []noteWire{n1, n2, n3}})
	for _, o := range r.Outcomes[1:] {
		if o.Code != "settled" || len(o.MissingBlobs) != 0 {
			t.Fatalf("a note in A: %+v", o)
		}
	}
	served := func(space string, img []byte) bool {
		t.Helper()
		g := f.image("GET", token, space, hashOf(img), nil)
		return g.status == 200 && bytes.Equal(g.body, img)
	}

	move := n1
	move.Text, move.Space, move.Base, move.At = nil, spaceB, r.Outcomes[1].Note.Revision, past(time.Second)
	if o := f.round(token, roundWire{Notes: []noteWire{move}}).Outcomes[0]; o.Code != "settled" || o.Note.Space != spaceB || len(o.MissingBlobs) != 0 {
		t.Fatalf("the note moved alone: %+v", o)
	}
	if !served(spaceB, alone) || !served(spaceA, alone) {
		t.Fatal("the image of a note moved alone is not served from both spaces")
	}

	project.Space, project.Base, project.At = spaceC, r.Outcomes[0].Project.Revision, past(time.Second)
	f.round(token, roundWire{Projects: []projectWire{project}})
	if !served(spaceC, withProject) || !served(spaceA, withProject) {
		t.Fatal("the image of a note moved with its project is not served from both spaces")
	}

	moveLate := n3
	moveLate.Text, moveLate.Space, moveLate.Base, moveLate.At = nil, full, r.Outcomes[3].Note.Revision, past(time.Second)
	o := f.round(token, roundWire{Notes: []noteWire{moveLate}}).Outcomes[0]
	if o.Code != "settled" || o.Note == nil || o.Note.Space != full || !slices.Equal(o.MissingBlobs, []string{hashOf(late)}) {
		t.Fatalf("a note moved into a space without room: %+v", o)
	}
	if served(full, late) {
		t.Fatal("an image past the room of its new space is served there")
	}
}

// Images nothing uses are removed, after a while.
//
// Store.UnusedBlobs(age) and Store.BlobHeld, as cmd/api calls them every hour. Rows are made old by moving their
// created_at back in the database.
//   - An image no note of its space declares, older than age: its row goes, and its hash is returned because no
//     other space holds it.
//   - The same image held also by another space where a note declares it: the row of the first space goes, the
//     hash is NOT returned.
//   - Kept: an image younger than age; one a note alive in the space declares; one only a VERSION of such a note
//     declares (a restore would need it).
//   - A note is deleted: its images become unused, and go after age.
//   - A space is deleted: its rows go with it; BlobHeld then says false for what only it held, and UnusedBlobs
//     returns it at once, so that its file goes too.
func TestUnusedImagesAreRemoved(t *testing.T) {
	f, _, dir := imageFixture(t, nil)
	ctx := context.Background()
	_, a := f.account("owner")
	token := a.AccessToken
	s1, s2, s3 := f.space(token, "One").ID, f.space(token, "Two").ID, f.space(token, "Three").ID
	const age = 45 * 24 * time.Hour
	img := map[string][]byte{}
	for i, name := range []string{"unused", "shared", "young", "noted", "versioned", "ofADeletedNote", "ofADeletedSpace"} {
		img[name] = anImage(t, "image/png", i)
	}
	put := func(space, name string) {
		t.Helper()
		if r := f.putImage(token, space, hashOf(img[name]), "image/png", img[name]); r.status != 204 {
			t.Fatalf("%s: %d %s", name, r.status, r.body)
		}
	}
	for _, name := range []string{"unused", "shared", "young", "noted", "versioned", "ofADeletedNote"} {
		put(s1, name)
	}
	put(s2, "shared")
	put(s3, "ofADeletedSpace")
	declaring := func(space string, names ...string) noteWire {
		n := aNote(space, "With images", "")
		for _, name := range names {
			n.Text.Blobs = append(n.Text.Blobs, blobRefWire{File: hashOf(img[name]) + ".png", W: 1, H: 1, Bytes: int64(len(img[name]))})
		}
		return n
	}
	versioned, ofADeletedNote := declaring(s1, "versioned"), declaring(s1, "ofADeletedNote")
	r := f.round(token, roundWire{Notes: []noteWire{declaring(s2, "shared"), declaring(s1, "noted"), versioned, ofADeletedNote}})
	// Another device replaces the text that declared "versioned": that text is now only a version.
	replaced := versioned
	replaced.Text = &noteTextWire{Title: "Without images", Body: "", UpdatedAt: past(time.Second), Blobs: []blobRefWire{}}
	f.round(f.device("owner"), roundWire{Notes: []noteWire{replaced}})
	if v := f.versions(token, versioned.ID); len(v) != 1 {
		t.Fatalf("no version declares the image: %+v", v)
	}
	old := func(space, name string) {
		t.Helper()
		if _, err := f.store.DB.Exec(`UPDATE blobs SET created_at=now()-interval '46 days' WHERE space_id=$1 AND sha256=decode($2,'hex')`, space, hashOf(img[name])); err != nil {
			t.Fatal(err)
		}
	}
	for _, name := range []string{"unused", "shared", "noted", "versioned"} {
		old(s1, name)
	}
	old(s2, "shared")
	rows := func(space, name string) int {
		t.Helper()
		var n int
		if err := f.store.DB.QueryRow(`SELECT count(*) FROM blobs WHERE space_id=$1 AND sha256=decode($2,'hex')`, space, hashOf(img[name])).Scan(&n); err != nil {
			t.Fatal(err)
		}
		return n
	}
	// What cmd/api does every hour.
	cleanup := func() []string {
		t.Helper()
		hashes, err := f.store.UnusedBlobs(ctx, age)
		if err != nil {
			t.Fatal(err)
		}
		for _, hash := range hashes {
			held, err := f.store.BlobHeld(ctx, hash)
			if err != nil {
				t.Fatal(err)
			}
			if !held {
				if err = dir.Delete(ctx, hash); err != nil {
					t.Fatal(err)
				}
			}
		}
		slices.Sort(hashes)
		return hashes
	}
	onDisk := func(name string) bool {
		t.Helper()
		file, _, err := dir.Open(ctx, hashOf(img[name]))
		if errors.Is(err, blob.ErrNotFound) {
			return false
		}
		if err != nil {
			t.Fatal(err)
		}
		file.Close()
		return true
	}

	if got := cleanup(); !slices.Equal(got, []string{hashOf(img["unused"])}) {
		t.Fatalf("the first cleanup returned %v, want only the unused image", got)
	}
	if rows(s1, "unused") != 0 || onDisk("unused") {
		t.Fatal("the unused image is still there")
	}
	if rows(s1, "shared") != 0 || rows(s2, "shared") != 1 || !onDisk("shared") {
		t.Fatal("an image another space uses: the first space's row stays, or the file went")
	}
	for _, name := range []string{"young", "noted", "versioned", "ofADeletedNote"} {
		if rows(s1, name) != 1 || !onDisk(name) {
			t.Fatalf("the %s image is gone", name)
		}
	}

	f.round(token, roundWire{Deleted: []goneWire{{Kind: "note", ID: ofADeletedNote.ID, At: time.Now().UTC(), Base: r.Outcomes[3].Note.Revision}}})
	if got := cleanup(); len(got) != 0 || rows(s1, "ofADeletedNote") != 1 {
		t.Fatalf("the image of a note just deleted went before its age: %v", got)
	}
	old(s1, "ofADeletedNote")
	if got := cleanup(); !slices.Equal(got, []string{hashOf(img["ofADeletedNote"])}) || onDisk("ofADeletedNote") {
		t.Fatalf("the image of a deleted note, once old: %v", got)
	}

	held, err := f.store.BlobHeld(ctx, hashOf(img["ofADeletedSpace"]))
	if err != nil || !held {
		t.Fatalf("an image of a space alive is not held: %v %v", held, err)
	}
	f.call("DELETE", "/v1/spaces/"+s3, nil, token, 204)
	if held, err = f.store.BlobHeld(ctx, hashOf(img["ofADeletedSpace"])); err != nil || held {
		t.Fatalf("an image only a deleted space held is still held: %v %v", held, err)
	}
	if got := cleanup(); !slices.Equal(got, []string{hashOf(img["ofADeletedSpace"])}) || onDisk("ofADeletedSpace") {
		t.Fatalf("the image of a deleted space: %v", got)
	}
	if got := cleanup(); len(got) != 0 {
		t.Fatalf("a cleanup with nothing to do returned %v", got)
	}
}

// A server with no place for images says so.
//
// A server made without Options.Blobs.
//   - PUT, GET and HEAD of a blob: 503 disabled.
//   - GET /v1/capabilities has sync.blobs = false.
//   - Notes with images are synchronized all the same, every image in missing_blobs.
func TestServerWithoutImages(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	space := f.space(token, "Notes").ID
	one, two := anImage(t, "image/png", 0), anImage(t, "image/gif", 1)
	if r := f.putImage(token, space, hashOf(one), "image/png", one); r.status != 503 || !strings.Contains(string(r.body), `"disabled"`) {
		t.Fatalf("PUT: %d %s", r.status, r.body)
	}
	for _, method := range []string{"GET", "HEAD"} {
		if r := f.image(method, token, space, hashOf(one), nil); r.status != 503 {
			t.Fatalf("%s: %d", method, r.status)
		}
	}
	if c := parse[capabilitiesJSON](t, f.call("GET", "/v1/capabilities", nil, "", 200)); c.Sync.Blobs == nil || *c.Sync.Blobs {
		t.Fatalf("a server without images says it has them: %+v", c.Sync)
	}
	n := aNote(space, "With images", "")
	n.Text.Blobs = []blobRefWire{{File: hashOf(one) + ".png", W: 1, H: 1, Bytes: int64(len(one))}, {File: hashOf(two) + ".gif", W: 1, H: 1, Bytes: int64(len(two))}}
	if o := f.round(token, roundWire{Notes: []noteWire{n}}).Outcomes[0]; o.Code != "settled" || !slices.Equal(o.MissingBlobs, []string{hashOf(one), hashOf(two)}) {
		t.Fatalf("a note with images: %+v", o)
	}
}

// ---- images and their routes

// imageFixture is a server with a place for images on t.TempDir(): it returns the fixture, the directory's root
// and the directory.
func imageFixture(t *testing.T, change func(*httpapi.Options)) (*fixture, string, *blob.Dir) {
	t.Helper()
	root := filepath.Join(t.TempDir(), "blobs")
	dir, err := blob.NewDir(root)
	if err != nil {
		t.Fatal(err)
	}
	f := newFixtureWith(t, func(o *httpapi.Options) {
		o.Blobs = dir
		if change != nil {
			change(o)
		}
	})
	return f, root, dir
}

// webp1x1 is a 1x1 lossless WebP.
var webp1x1 = []byte("RIFF\x1a\x00\x00\x00WEBPVP8L\x0d\x00\x00\x00\x2f\x00\x00\x00\x10\x07\x10\x11\x11\x88\x88\xfe\x07\x00")

// anImage is a small image of a type, a different one for every seed: seed+1 pixels wide for PNG, JPEG and GIF, a
// WebP with a chunk of its own after the image.
func anImage(t *testing.T, kind string, seed int) []byte {
	t.Helper()
	m := image.NewRGBA(image.Rect(0, 0, seed+1, 1))
	for x := 0; x <= seed; x++ {
		m.Set(x, 0, color.RGBA{uint8(40 * x), 0x80, uint8(seed), 0xff})
	}
	var b bytes.Buffer
	var err error
	switch kind {
	case "image/png":
		err = png.Encode(&b, m)
	case "image/jpeg":
		err = jpeg.Encode(&b, m, nil)
	case "image/gif":
		err = gif.Encode(&b, m, nil)
	case "image/webp":
		b.Write(webp1x1)
		if seed > 0 {
			b.WriteString("XTRA\x04\x00\x00\x00")
			_ = binary.Write(&b, binary.LittleEndian, uint32(seed))
		}
		out := b.Bytes()
		binary.LittleEndian.PutUint32(out[4:8], uint32(len(out)-8))
		return out
	default:
		t.Fatalf("no test image of type %s", kind)
	}
	if err != nil {
		t.Fatal(err)
	}
	return b.Bytes()
}

// noise is a PNG of side×side random pixels: an image that does not compress, to fill a space's room.
func noise(t *testing.T, side int) []byte {
	t.Helper()
	m := image.NewRGBA(image.Rect(0, 0, side, side))
	if _, err := rand.Read(m.Pix); err != nil {
		t.Fatal(err)
	}
	var b bytes.Buffer
	if err := png.Encode(&b, m); err != nil {
		t.Fatal(err)
	}
	return b.Bytes()
}

func hashOf(b []byte) string {
	sum := sha256.Sum256(b)
	return hex.EncodeToString(sum[:])
}

// imageAnswer is the answer of a blob route.
type imageAnswer struct {
	status int
	header http.Header
	body   []byte
}

func (f *fixture) rawRequest(method, path, token string, body io.Reader) *http.Request {
	f.t.Helper()
	req, err := http.NewRequest(method, f.server.URL+path, body)
	if err != nil {
		f.t.Fatal(err)
	}
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	return req
}

func (f *fixture) imageRequest(method, token, space, sha string, body io.Reader) *http.Request {
	return f.rawRequest(method, "/v1/spaces/"+space+"/blobs/"+sha, token, body)
}

func (f *fixture) send(req *http.Request) imageAnswer {
	f.t.Helper()
	res, err := f.server.Client().Do(req)
	if err != nil {
		f.t.Fatal(err)
	}
	defer res.Body.Close()
	body, err := io.ReadAll(res.Body)
	if err != nil {
		f.t.Fatal(err)
	}
	return imageAnswer{res.StatusCode, res.Header, body}
}

// putImage uploads an image with a Content-Type; an empty kind sends none.
func (f *fixture) putImage(token, space, sha, kind string, body []byte) imageAnswer {
	f.t.Helper()
	req := f.imageRequest("PUT", token, space, sha, bytes.NewReader(body))
	if kind != "" {
		req.Header.Set("Content-Type", kind)
	}
	return f.send(req)
}

// image is a GET or a HEAD of an image, with headers.
func (f *fixture) image(method, token, space, sha string, header map[string]string) imageAnswer {
	f.t.Helper()
	req := f.imageRequest(method, token, space, sha, nil)
	for name, value := range header {
		req.Header.Set(name, value)
	}
	return f.send(req)
}

// used is how many bytes of images a space holds.
func (f *fixture) used(space string) int64 {
	f.t.Helper()
	var n int64
	if err := f.store.DB.QueryRow(`SELECT coalesce(sum(bytes),0) FROM blobs WHERE space_id=$1`, space).Scan(&n); err != nil {
		f.t.Fatal(err)
	}
	return n
}

// filesUnder lists the files under the root of the images, temporary ones included.
func filesUnder(t *testing.T, root string) []string {
	t.Helper()
	var out []string
	err := filepath.WalkDir(root, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if !d.IsDir() {
			out = append(out, path)
		}
		return nil
	})
	if err != nil {
		t.Fatal(err)
	}
	return out
}
