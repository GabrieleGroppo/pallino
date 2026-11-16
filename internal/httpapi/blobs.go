package httpapi

import "net/http"

// blobRoutes: the images of the notes of a space (docs/API.md, "Immagini"). Phase 5.
//
// An image belongs to the space, not to who uploaded it: every member has to be able to download the images of
// the notes they share. It is named by the SHA-256 of its content, so it never changes: uploading twice is
// harmless and an answer can be cached forever.
//
// These routes carry bytes, not JSON, and need their own deadline (60 s, with sync: api.go) and their own body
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

// putBlob: PUT /v1/spaces/{space}/blobs/{sha256}, the body is the file. In order:
//  1. bearerToken, or 401; {space} a UUID and {sha256} 64 lowercase hex, or 400 invalid_input;
//  2. Content-Type one of cloud.BlobTypes, or 415 unsupported_media_type;
//  3. Content-Length present and at most Limits.BlobBytes, or 411 length_required / 413 blob_too_large;
//  4. store.BlobRoom: 404, 413 quota_exceeded, or held → 204 at once, without reading the body;
//  5. the first 512 bytes through cloud.SniffBlobType: it has to be the declared type, or 415;
//  6. Options.Blobs.Put with the whole body: 413 blob_too_large, 400 hash_mismatch;
//  7. store.AddBlob, then 204 with no body.
//
// A file saved at step 6 whose step 7 fails stays unreferenced, and the cleanup of postgres/blobs.go removes it.
func (a *API) putBlob(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// getBlob: GET and HEAD /v1/spaces/{space}/blobs/{sha256}. store.Blob (404 when the caller is not a member or the
// space does not hold it), then the file through http.ServeContent, which answers ranges and If-None-Match, with:
//
//	Content-Type: the type recorded at upload
//	ETag: "<sha256>"
//	Cache-Control: private, max-age=31536000, immutable   (in place of the no-store of every other route)
//
// A file the index knows and the store has lost is 404, logged as a failure.
func (a *API) getBlob(w http.ResponseWriter, r *http.Request) { notImplemented(w) }
