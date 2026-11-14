package httpapi

import (
	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"net/http"
	"strings"
	"time"
)

type projectInput struct {
	ID           string    `json:"id"`
	SpaceID      string    `json:"space_id"`
	Name         string    `json:"name"`
	UpdatedAt    time.Time `json:"updated_at"`
	BaseRevision int64     `json:"base_revision"`
}
type projectDeleteInput struct {
	ID           string    `json:"id"`
	DeletedAt    time.Time `json:"deleted_at"`
	BaseRevision int64     `json:"base_revision"`
}
type contentRequest struct {
	Since         int64                `json:"since"`
	Epoch         string               `json:"epoch"`
	Projects      []projectInput       `json:"projects"`
	Deleted       []projectDeleteInput `json:"deleted"`
	Spaces        []syncSpaceDTO       `json:"spaces"`
	DeletedSpaces []tombstoneDTO       `json:"deleted_spaces"`
}
type projectDTO struct {
	ID        string    `json:"id"`
	SpaceID   string    `json:"space_id"`
	Name      string    `json:"name"`
	UpdatedAt time.Time `json:"updated_at"`
	Revision  int64     `json:"revision"`
}
type contentDeletionDTO struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
	Revision  int64     `json:"revision"`
}
type outcomeDTO struct {
	ID      string              `json:"id"`
	Code    string              `json:"code"`
	Reason  string              `json:"reason,omitempty"`
	Project *projectDTO         `json:"project,omitempty"`
	Deleted *contentDeletionDTO `json:"deleted,omitempty"`
}
type deltaDTO struct {
	Epoch     string               `json:"epoch"`
	Revision  int64                `json:"revision"`
	NextSince int64                `json:"next_since"`
	More      bool                 `json:"more"`
	Projects  []projectDTO         `json:"projects"`
	Deleted   []contentDeletionDTO `json:"deleted"`
	Outcomes  []outcomeDTO         `json:"outcomes"`
	Spaces    syncResponseDTO      `json:"spaces"`
}

func projectFrom(p cloud.Project) projectDTO {
	return projectDTO{p.ID, p.SpaceID, p.Name, p.UpdatedAt.UTC(), p.Revision}
}
func deltaFrom(d cloud.SyncDelta) deltaDTO {
	out := deltaDTO{Epoch: d.Epoch, Revision: d.Revision, NextSince: d.NextSince, More: d.More, Projects: []projectDTO{}, Deleted: []contentDeletionDTO{}, Outcomes: []outcomeDTO{}, Spaces: syncResponseFrom(d.Spaces)}
	for _, p := range d.Projects {
		out.Projects = append(out.Projects, projectFrom(p))
	}
	for _, v := range d.Deleted {
		out.Deleted = append(out.Deleted, contentDeletionDTO{v.ID, v.DeletedAt.UTC(), v.Revision})
	}
	for _, v := range d.Outcomes {
		o := outcomeDTO{ID: v.ID, Code: v.Code, Reason: v.Reason}
		if v.Project != nil {
			p := projectFrom(*v.Project)
			o.Project = &p
		}
		if v.Deleted != nil {
			o.Deleted = &contentDeletionDTO{v.Deleted.ID, v.Deleted.DeletedAt.UTC(), v.Deleted.Revision}
		}
		out.Outcomes = append(out.Outcomes, o)
	}
	return out
}
func (a *API) contentRoutes(mux *http.ServeMux) {
	mux.HandleFunc("POST /v1/sync", a.limited(a.apiLimiter, false, a.contentSync))
	mux.HandleFunc("GET /v1/capabilities", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]string{"push_project_id": a.options.PushProjectID})
	})
	mux.HandleFunc("PUT /v1/devices/me", a.limited(a.apiLimiter, false, func(w http.ResponseWriter, r *http.Request) {
		if a.options.PushProjectID == "" {
			writeError(w, 503, "push_disabled", "Push is not configured")
			return
		}
		var in struct {
			Token string `json:"token"`
		}
		if !decodeJSON(w, r, &in) {
			return
		}
		result, err := a.store.Execute(r.Context(), auth.TokenHash(bearerToken(r)), cloud.Command{Op: "devices.register", DeviceToken: in.Token})
		_ = result
		if err != nil {
			cloudError(w, err)
			return
		}
		w.WriteHeader(204)
	}))
	mux.HandleFunc("DELETE /v1/devices/me", a.limited(a.apiLimiter, false, func(w http.ResponseWriter, r *http.Request) {
		_, err := a.store.Execute(r.Context(), auth.TokenHash(bearerToken(r)), cloud.Command{Op: "devices.delete"})
		if err != nil {
			cloudError(w, err)
			return
		}
		w.WriteHeader(204)
	}))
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
