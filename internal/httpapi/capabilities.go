package httpapi

import (
	"net/http"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// capabilityRoutes: what this server can do, and the push registration of a session's device.
func (a *API) capabilityRoutes(mux *http.ServeMux) {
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
