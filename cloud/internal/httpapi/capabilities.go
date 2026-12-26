package httpapi

import (
	"net/http"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// capabilityRoutes: what this server can do, and the push registration of a session's device.
func (a *API) capabilityRoutes(mux *http.ServeMux) {
	mux.HandleFunc("GET /v1/capabilities", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, a.capabilities())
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

// syncKinds are the kinds of content POST /v1/sync accepts.
var syncKinds = []cloud.Kind{cloud.KindProject, cloud.KindNote, cloud.KindTask}

func accepts(kind cloud.Kind) bool {
	for _, k := range syncKinds {
		if k == kind {
			return true
		}
	}
	return false
}

func (a *API) capabilities() capabilitiesDTO {
	kinds := make([]string, 0, len(syncKinds))
	for _, k := range syncKinds {
		kinds = append(kinds, string(k))
	}
	l := a.options.Limits
	return capabilitiesDTO{
		PushProjectID: a.options.PushProjectID,
		PasswordReset: a.options.PasswordLinks != nil,
		Sync: syncCapabilitiesDTO{
			Protocol: 2, Kinds: kinds, Sharing: true, Versions: true, Blobs: a.options.Blobs != nil, ProjectIcons: true, SpaceLooks: true,
			Limits: limitsDTO{
				BodyBytes: l.BodyBytes, Writes: l.Writes, PageRecords: l.PageRecords, PageBytes: l.PageBytes,
				NoteTitleChars: l.NoteTitleChars, NoteTextBytes: l.NoteTextBytes, NoteDataBytes: l.NoteDataBytes,
				TaskDataBytes: l.TaskDataBytes, NoteBlobs: l.NoteBlobs, BlobBytes: l.BlobBytes,
				SpaceBlobBytes: l.SpaceBlobBytes, SpaceMembers: l.SpaceMembers, SpaceInvitations: l.SpaceInvitations,
				NoteVersions: l.NoteVersions,
			},
		},
		Agent: agentCapabilitiesDTO{Keys: l.AccountKeys, Page: l.KeyPage, Actions: grantDTO(cloud.KeyGrant{Actions: cloud.KeyActions}).Actions},
	}
}
