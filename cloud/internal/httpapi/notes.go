package httpapi

import (
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// noteRoutes: the versions of a note's text (docs/API.md, "Versioni"). Notes themselves have no routes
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
func (a *API) listNoteVersions(w http.ResponseWriter, r *http.Request) {
	token, note, _, ok := a.inNote(w, r, false)
	if !ok {
		return
	}
	list, err := a.store.NoteVersions(r.Context(), auth.TokenHash(token), note)
	if err != nil {
		a.refuse(w, err, "note versions")
		return
	}
	out := make([]noteVersionDTO, 0, len(list))
	for _, v := range list {
		out = append(out, versionFrom(v, false))
	}
	writeJSON(w, 200, out)
}

// getNoteVersion: GET /v1/notes/{note}/versions/{version}. 200 with one noteVersionDTO, body included.
func (a *API) getNoteVersion(w http.ResponseWriter, r *http.Request) {
	token, note, version, ok := a.inNote(w, r, true)
	if !ok {
		return
	}
	v, err := a.store.NoteVersion(r.Context(), auth.TokenHash(token), note, version)
	if err != nil {
		a.refuse(w, err, "note version")
		return
	}
	writeJSON(w, 200, versionFrom(v, true))
}

// restoreNoteVersion: POST /v1/notes/{note}/versions/{version}/restore, no body. 200 with restoredNoteDTO: the
// note as it now is, text included. Every device, the caller's too, also receives it at its next round.
func (a *API) restoreNoteVersion(w http.ResponseWriter, r *http.Request) {
	token, note, version, ok := a.inNote(w, r, true)
	if !ok {
		return
	}
	n, err := a.store.RestoreNoteVersion(r.Context(), auth.TokenHash(token), note, version, a.options.Limits)
	if err != nil {
		a.refuse(w, err, "note restore")
		return
	}
	writeJSON(w, 200, restoredNoteDTO{Note: noteFrom(n)})
}

// inNote reads the bearer token, the {note} of the path and, when withVersion, the {version}: 400 for an ID that
// is not a UUID, 401 without a token.
func (a *API) inNote(w http.ResponseWriter, r *http.Request, withVersion bool) (token, note, version string, ok bool) {
	note, version = r.PathValue("note"), r.PathValue("version")
	if !uuidPattern.MatchString(note) || (withVersion && !uuidPattern.MatchString(version)) {
		cloudError(w, cloud.ErrInvalid)
		return "", "", "", false
	}
	if token = bearerToken(r); token == "" {
		unauthorized(w)
		return "", "", "", false
	}
	return token, strings.ToLower(note), strings.ToLower(version), true
}
