package httpapi

import (
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// syncRoutes: the one exchange of content, POST /v1/sync.
func (a *API) syncRoutes(mux *http.ServeMux) {
	mux.HandleFunc("POST /v1/sync", a.limited(a.apiLimiter, false, a.contentSync))
}

func (a *API) contentSync(w http.ResponseWriter, r *http.Request) {
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	var in contentRequest
	if !decodeJSONUpTo(w, r, &in, syncBodyKiB) {
		return
	}
	c := cloud.Command{Op: "sync", Since: in.Since, Epoch: strings.ToLower(in.Epoch), SyncSpaces: in.Spaces != nil || in.DeletedSpaces != nil}
	c.Spaces, c.Deleted = (syncRequestDTO{in.Spaces, in.DeletedSpaces}).states()
	if !validSync(c.Spaces, c.Deleted) || len(in.Projects)+len(in.Deleted) > 200 || (in.Epoch != "" && !uuidPattern.MatchString(in.Epoch)) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	seen := map[string]bool{}
	valid := func(id string) bool {
		k := strings.ToLower(id)
		if !uuidPattern.MatchString(id) || seen[k] {
			return false
		}
		seen[k] = true
		return true
	}
	for _, p := range in.Projects {
		if !valid(p.ID) || !uuidPattern.MatchString(p.SpaceID) {
			cloudError(w, cloud.ErrInvalid)
			return
		}
		c.Projects = append(c.Projects, cloud.ProjectState{ID: strings.ToLower(p.ID), SpaceID: strings.ToLower(p.SpaceID), Name: p.Name, UpdatedAt: p.UpdatedAt, BaseRevision: p.BaseRevision})
	}
	for _, d := range in.Deleted {
		if !valid(d.ID) {
			cloudError(w, cloud.ErrInvalid)
			return
		}
		c.ProjectDeleted = append(c.ProjectDeleted, cloud.ProjectDeletion{ID: strings.ToLower(d.ID), DeletedAt: d.DeletedAt, BaseRevision: d.BaseRevision})
	}
	result, err := a.store.Execute(r.Context(), auth.TokenHash(token), c)
	if err != nil {
		cloudError(w, err)
		return
	}
	writeJSON(w, 200, deltaFrom(result.(cloud.SyncDelta)))
}
