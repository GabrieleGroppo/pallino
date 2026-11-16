package httpapi

import "net/http"

// noteRoutes: the versions of a note's text (docs/API.md, "Versioni"). Phase 3. Notes themselves have no routes
// of their own: they are read and written through POST /v1/sync, like everything a device keeps a copy of.
// Versions are asked for when somebody wants to look at them, and only online.
//
// The handlers follow the steps listed in members.go.
func (a *API) noteRoutes(mux *http.ServeMux) {
	routes := map[string]http.HandlerFunc{
		"GET /v1/notes/{note}/versions":                    a.listNoteVersions,
		"GET /v1/notes/{note}/versions/{version}":          a.getNoteVersion,
		"POST /v1/notes/{note}/versions/{version}/restore": a.restoreNoteVersion,
	}
	for pattern, handler := range routes {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, handler))
	}
}

// listNoteVersions: GET /v1/notes/{note}/versions. 200 with []noteVersionDTO without body, newest first.
func (a *API) listNoteVersions(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// getNoteVersion: GET /v1/notes/{note}/versions/{version}. 200 with one noteVersionDTO, body included.
func (a *API) getNoteVersion(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// restoreNoteVersion: POST /v1/notes/{note}/versions/{version}/restore, no body. 200 with restoredNoteDTO: the
// note as it now is, text included. Every device, the caller's too, also receives it at its next round.
func (a *API) restoreNoteVersion(w http.ResponseWriter, r *http.Request) { notImplemented(w) }
