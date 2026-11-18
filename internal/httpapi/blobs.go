package httpapi

import (
	"bytes"
	"errors"
	"io"
	"mime"
	"net/http"
	"regexp"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/blob"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// blobRoutes: the images of the notes of a space (docs/API.md, "Immagini").
//
// An image belongs to the space, not to who uploaded it: every member has to be able to download the images of
// the notes they share. It is named by the SHA-256 of its content, so it never changes: uploading twice is
// harmless and an answer can be cached forever.
//
// These routes carry bytes, not JSON, and have their own deadline (60 s, with sync: api.go) and their own body
// limit (Limits.BlobBytes). With Options.Blobs nil all three answer 503 disabled.
func (a *API) blobRoutes(mux *http.ServeMux) {
	routes := map[string]http.HandlerFunc{
		"PUT /v1/spaces/{space}/blobs/{sha256}": a.putBlob,
		// GET also serves HEAD: net/http routes a HEAD to the GET pattern, and http.ServeContent leaves the body out.
		"GET /v1/spaces/{space}/blobs/{sha256}": a.getBlob,
	}
	for pattern, handler := range routes {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, handler))
	}
}

// isBlobPath reports whether a path is one of the blob routes, which api.go gives the longer deadline.
func isBlobPath(path string) bool {
	rest, ok := strings.CutPrefix(path, "/v1/spaces/")
	if !ok {
		return false
	}
	parts := strings.Split(rest, "/")
	return len(parts) == 3 && parts[1] == "blobs"
}

// shaPattern is a hash as the blob routes name it: SHA-256 in lowercase hex.
var shaPattern = regexp.MustCompile(`^[0-9a-f]{64}$`)

// blobTarget reads the space and the hash of a blob route, answering for what is not there: 503 without a place
// for images, 401 without a token, 400 for a space that is not a UUID or a hash that is not 64 lowercase hex.
func (a *API) blobTarget(w http.ResponseWriter, r *http.Request) (token []byte, space, sha string, ok bool) {
	if a.options.Blobs == nil {
		cloudError(w, cloud.ErrDisabled)
		return nil, "", "", false
	}
	bearer := bearerToken(r)
	if bearer == "" {
		unauthorized(w)
		return nil, "", "", false
	}
	space, sha = r.PathValue("space"), r.PathValue("sha256")
	if !shaPattern.MatchString(sha) || !uuidPattern.MatchString(space) {
		cloudError(w, cloud.ErrInvalid)
		return nil, "", "", false
	}
	return auth.TokenHash(bearer), strings.ToLower(space), sha, true
}

// putBlob: PUT /v1/spaces/{space}/blobs/{sha256}, the body is the file. In order:
//  1. bearerToken, or 401; {space} a UUID and {sha256} 64 lowercase hex, or 400 invalid_input;
//  2. Content-Type one of cloud.BlobTypes, or 415 unsupported_media_type;
//  3. Content-Length present and at most Limits.BlobBytes, or 411 length_required / 413 blob_too_large;
//  4. store.BlobRoom: 404, 413 quota_exceeded, or held → 204 at once, without reading the body;
//  5. the first 512 bytes through cloud.SniffBlobType: it has to be the declared type, or 415;
//  6. Options.Blobs.Put with the whole body: 413 blob_too_large, 400 hash_mismatch; a body that ends before its
//     Content-Length, or can't be read, is 400 invalid_input;
//  7. store.AddBlob, then 204 with no body.
//
// A file saved at step 6 whose step 7 fails stays unreferenced, and the cleanup of postgres/blobs.go removes it.
func (a *API) putBlob(w http.ResponseWriter, r *http.Request) {
	token, space, sha, ok := a.blobTarget(w, r)
	if !ok {
		return
	}
	declared, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if _, known := cloud.BlobTypes[declared]; err != nil || !known {
		writeError(w, 415, "unsupported_media_type", "Content-Type must be image/webp, image/png, image/jpeg or image/gif")
		return
	}
	l := a.options.Limits
	switch {
	case r.ContentLength < 0:
		writeError(w, 411, "length_required", "Content-Length is required")
		return
	case r.ContentLength > l.BlobBytes:
		cloudError(w, cloud.ErrTooLarge)
		return
	}
	held, err := a.store.BlobRoom(r.Context(), token, space, sha, r.ContentLength, l)
	if err != nil {
		a.blobError(w, err, "blob room")
		return
	}
	if held {
		w.WriteHeader(204)
		return
	}
	body := http.MaxBytesReader(w, r.Body, l.BlobBytes)
	head := make([]byte, 512)
	n, err := io.ReadFull(body, head)
	if err != nil && !errors.Is(err, io.ErrUnexpectedEOF) && !errors.Is(err, io.EOF) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	head = head[:n]
	if cloud.SniffBlobType(head) != declared {
		writeError(w, 415, "unsupported_media_type", "the content is not of its Content-Type")
		return
	}
	size, err := a.options.Blobs.Put(r.Context(), sha, io.MultiReader(bytes.NewReader(head), body), l.BlobBytes)
	if err == nil && size != r.ContentLength {
		// net/http reads no more than Content-Length; less is a body that ended early, and its hash can't match.
		err = cloud.ErrInvalid
	}
	var tooLarge *http.MaxBytesError
	switch {
	case err == nil:
	case errors.Is(err, cloud.ErrTooLarge), errors.As(err, &tooLarge):
		cloudError(w, cloud.ErrTooLarge)
		return
	case errors.Is(err, cloud.ErrHashMismatch):
		cloudError(w, cloud.ErrHashMismatch)
		return
	case errors.Is(err, io.ErrUnexpectedEOF), errors.Is(err, cloud.ErrInvalid):
		cloudError(w, cloud.ErrInvalid)
		return
	default:
		if r.Context().Err() == nil {
			a.internalError(w, "blob put")
		}
		return
	}
	if err = a.store.AddBlob(r.Context(), token, space, cloud.BlobInfo{SHA256: sha, Bytes: size, Mime: declared}, l); err != nil {
		a.blobError(w, err, "blob add")
		return
	}
	w.WriteHeader(204)
}

// getBlob: GET and HEAD /v1/spaces/{space}/blobs/{sha256}. store.Blob (404 when the caller is not a member or the
// space does not hold it), then the file through http.ServeContent, which answers ranges and If-None-Match, with:
//
//	Content-Type: the type recorded at upload
//	ETag: "<sha256>"
//	Cache-Control: private, max-age=31536000, immutable   (in place of the no-store of every other route)
//
// A file the index knows and the store has lost is 404, logged as a failure.
func (a *API) getBlob(w http.ResponseWriter, r *http.Request) {
	token, space, sha, ok := a.blobTarget(w, r)
	if !ok {
		return
	}
	info, err := a.store.Blob(r.Context(), token, space, sha)
	if err != nil {
		a.blobError(w, err, "blob read")
		return
	}
	file, _, err := a.options.Blobs.Open(r.Context(), sha)
	if errors.Is(err, blob.ErrNotFound) {
		a.logger.Error("request failed", "operation", "blob open", "error", "the index holds a file the store has lost")
		cloudError(w, cloud.ErrNotFound)
		return
	}
	if err != nil {
		a.internalError(w, "blob open")
		return
	}
	defer file.Close()
	h := w.Header()
	h.Set("Content-Type", info.Mime)
	h.Set("ETag", `"`+sha+`"`)
	h.Set("Cache-Control", "private, max-age=31536000, immutable")
	http.ServeContent(w, r, "", time.Time{}, file)
}

// blobError answers a refusal of the store, and logs what is not one.
func (a *API) blobError(w http.ResponseWriter, err error, operation string) {
	if isDomainError(err) {
		cloudError(w, err)
		return
	}
	a.internalError(w, operation)
}
