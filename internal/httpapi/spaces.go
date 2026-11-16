package httpapi

import (
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

func (a *API) spaceRoutes(mux *http.ServeMux) {
	routes := map[string]string{
		"GET /v1/spaces": "spaces.list", "POST /v1/spaces": "spaces.create",
		"GET /v1/spaces/{space}": "spaces.get", "PATCH /v1/spaces/{space}": "spaces.update", "DELETE /v1/spaces/{space}": "spaces.delete",
		"POST /v1/spaces/sync": "spaces.sync",
	}
	for pattern, op := range routes {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, func(w http.ResponseWriter, r *http.Request) { a.command(w, r, op) }))
	}
}
func (a *API) command(w http.ResponseWriter, r *http.Request, op string) {
	c := cloud.Command{Op: op, SpaceID: r.PathValue("space")}
	if c.SpaceID != "" && !uuidPattern.MatchString(c.SpaceID) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	if op == "spaces.create" || op == "spaces.update" {
		var in spaceInput
		if !decodeJSON(w, r, &in) {
			return
		}
		c.Name, c.Palette, c.Prompt, c.Version = in.Name, in.Palette, in.Prompt, in.Version
	}
	if op == "spaces.sync" {
		var in syncRequestDTO
		// Prompts reach 10,000 characters each: a full state needs more room.
		if !decodeJSONUpTo(w, r, &in, syncBodyKiB) {
			return
		}
		c.Spaces, c.Deleted = in.states()
		if !validSync(c.Spaces, c.Deleted) {
			cloudError(w, cloud.ErrInvalid)
			return
		}
	}
	result, err := a.store.Execute(r.Context(), auth.TokenHash(token), c)
	if err != nil {
		if !isDomainError(err) {
			a.logger.Error("space operation failed", "operation", op)
		}
		cloudError(w, err)
		return
	}
	if result == nil {
		w.WriteHeader(204)
		return
	}
	status := 200
	if op == "spaces.create" {
		status = 201
	}
	writeJSON(w, status, spaceResponse(result))
}

// Limits of one synchronization request.
const (
	syncBodyKiB    = 1024
	maxSyncSpaces  = 100
	maxSyncDeleted = 1000
)

// validSync checks the protocol: valid UUIDs, each at most once across both
// lists, within the limits. Fields are validated by the store.
func validSync(spaces []cloud.SpaceState, deleted []cloud.Tombstone) bool {
	if len(spaces) > maxSyncSpaces || len(deleted) > maxSyncDeleted {
		return false
	}
	seen := map[string]bool{}
	ids := make([]string, 0, len(spaces)+len(deleted))
	for _, s := range spaces {
		ids = append(ids, s.ID)
	}
	for _, d := range deleted {
		ids = append(ids, d.ID)
	}
	for _, id := range ids {
		key := strings.ToLower(id)
		if !uuidPattern.MatchString(id) || seen[key] {
			return false
		}
		seen[key] = true
	}
	return true
}
