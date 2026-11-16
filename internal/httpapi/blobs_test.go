package httpapi_test

import "testing"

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
func TestImageGoesUpAndComesDown(t *testing.T) { phase(t, 5) }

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
func TestImageIsChecked(t *testing.T) { phase(t, 5) }

// An image belongs to a space, and a file on the disk gives no access to it.
//
// The owner uploads an image to a shared space.
//   - The member gets it. An outsider: 404, on GET, HEAD and PUT alike.
//   - The owner asks for the same hash in ANOTHER space of its own: 404, though the file is there.
//   - Uploading it to that other space: 204, and then it is there too; the directory still has one file.
//   - A member who was removed: 404.
func TestImageBelongsToTheSpace(t *testing.T) { phase(t, 5) }

// A space has room for Limits.SpaceBlobBytes of images.
//
// Limits.SpaceBlobBytes = the size of two test images.
//   - A third image: 413 quota_exceeded, and nothing is saved.
//   - One of the two again: 204 (it is held; nothing is added).
//   - Another space of the same account has its own room.
func TestSpaceHasRoomForItsImages(t *testing.T) { phase(t, 5) }

// A note says which images it uses, and the server says which it does not have.
//
// A note whose text declares two images in `blobs`; only the first was uploaded.
//   - The note's outcome is "settled" with missing_blobs = [the second's hash]: the note is saved all the same.
//   - After uploading the second, sending the note again (unchanged): no missing_blobs, and no new revision.
//   - Another device receives the note with both in text.blobs, with file, w, h and bytes as sent: it downloads
//     each from the note's space, and shows a placeholder for one that answers 404.
func TestNoteSaysWhichImagesAreMissing(t *testing.T) { phase(t, 5) }

// A note that changes space takes its images along.
//
// A note with an image in space A is moved to space B of the same account, alone or with its project.
//   - The image is served from B, without anyone uploading it again; it is still served from A.
//   - With B's room full, the note moves all the same, and its outcome lists the image in missing_blobs.
func TestNoteMovingTakesItsImages(t *testing.T) { phase(t, 5) }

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
//   - A space is deleted: its rows go with it; BlobHeld then says false for what only it held.
func TestUnusedImagesAreRemoved(t *testing.T) { phase(t, 5) }

// A server with no place for images says so.
//
// A server made without Options.Blobs.
//   - PUT, GET and HEAD of a blob: 503 disabled.
//   - GET /v1/capabilities has sync.blobs = false.
//   - Notes with images are synchronized all the same, every image in missing_blobs.
func TestServerWithoutImages(t *testing.T) { phase(t, 5) }
