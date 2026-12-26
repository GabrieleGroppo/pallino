package httpapi

import (
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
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
	var in roundRequest
	if !decodeJSONBytes(w, r, &in, a.options.Limits.BodyBytes) {
		return
	}
	req, ok := in.request(a.options.Limits)
	if !ok {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	delta, err := a.store.Sync(r.Context(), auth.TokenHash(token), req)
	if err != nil {
		cloudError(w, err)
		return
	}
	writeJSON(w, 200, roundFrom(delta))
}

// request checks what is an error of the whole request (docs/API.md, "Richiesta") and turns the rest into the
// domain's request; what makes one record unusable on its own is left to the store, which answers it in its
// outcome. The page is read by the store, which knows the head it was issued with.
func (in roundRequest) request(l cloud.Limits) (cloud.SyncRequest, bool) {
	out := cloud.SyncRequest{Since: in.Since, Epoch: strings.ToLower(in.Epoch), Page: in.Page, Limits: l,
		SyncSpaces: in.Spaces != nil || in.DeletedSpaces != nil}
	out.Spaces, out.DeletedSpaces = (syncRequestDTO{in.Spaces, in.DeletedSpaces}).states()
	if in.Since < 0 || (in.Epoch != "" && !uuidPattern.MatchString(in.Epoch)) || !validSync(out.Spaces, out.DeletedSpaces) ||
		len(in.Projects)+len(in.Notes)+len(in.Tasks)+len(in.Deleted) > l.Writes {
		return out, false
	}
	// Kinds this server does not announce are not accepted (capabilities.go).
	if len(in.Tasks) > 0 && !accepts(cloud.KindTask) {
		return out, false
	}
	// An ID once per kind, across writes and deletions.
	seen := map[cloud.Kind]map[string]bool{}
	once := func(kind cloud.Kind, id string) bool {
		if !uuidPattern.MatchString(id) {
			return false
		}
		if seen[kind] == nil {
			seen[kind] = map[string]bool{}
		}
		id = strings.ToLower(id)
		if seen[kind][id] {
			return false
		}
		seen[kind][id] = true
		return true
	}
	for _, p := range in.Projects {
		if !once(cloud.KindProject, p.ID) || !uuidPattern.MatchString(p.SpaceID) {
			return out, false
		}
		out.Projects = append(out.Projects, cloud.ProjectState{ID: strings.ToLower(p.ID), SpaceID: strings.ToLower(p.SpaceID), Name: p.Name, Icon: p.Icon, UpdatedAt: p.UpdatedAt, BaseRevision: p.BaseRevision})
	}
	link := func(id *string) (string, bool) {
		if id == nil {
			return "", true
		}
		return strings.ToLower(*id), uuidPattern.MatchString(*id)
	}
	for _, n := range in.Notes {
		project, ok := link(n.ProjectID)
		if !ok || !once(cloud.KindNote, n.ID) || !uuidPattern.MatchString(n.SpaceID) {
			return out, false
		}
		note := cloud.NoteState{ID: strings.ToLower(n.ID), SpaceID: strings.ToLower(n.SpaceID), ProjectID: project,
			UpdatedAt: n.UpdatedAt, BaseRevision: n.BaseRevision, Data: []byte(n.Data)}
		if t := n.Text; t != nil {
			note.Text = &cloud.NoteText{Title: t.Title, Body: t.Body, UpdatedAt: t.UpdatedAt, BaseRevision: t.BaseRevision}
			for _, b := range t.Blobs {
				note.Text.Blobs = append(note.Text.Blobs, cloud.BlobRef{File: b.File, W: b.W, H: b.H, Bytes: b.Bytes})
			}
		}
		out.Notes = append(out.Notes, note)
	}
	for _, v := range in.Tasks {
		project, okProject := link(v.ProjectID)
		note, okNote := link(v.NoteID)
		parent, okParent := link(v.ParentID)
		if !okProject || !okNote || !okParent || !once(cloud.KindTask, v.ID) || !uuidPattern.MatchString(v.SpaceID) {
			return out, false
		}
		out.Tasks = append(out.Tasks, cloud.TaskState{ID: strings.ToLower(v.ID), SpaceID: strings.ToLower(v.SpaceID),
			ProjectID: project, NoteID: note, ParentID: parent, UpdatedAt: v.UpdatedAt, BaseRevision: v.BaseRevision, Data: []byte(v.Data)})
	}
	for _, d := range in.Deleted {
		kind := cloud.Kind(d.Kind)
		if d.Kind == "" {
			kind = cloud.KindProject
		}
		if !accepts(kind) || !once(kind, d.ID) {
			return out, false
		}
		out.Deleted = append(out.Deleted, cloud.Deletion{Kind: kind, ID: strings.ToLower(d.ID), DeletedAt: d.DeletedAt, BaseRevision: d.BaseRevision})
	}
	return out, true
}
