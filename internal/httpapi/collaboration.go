package httpapi

import (
	"context"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"regexp"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

type Options struct {
	PublicURL            string
	RegistrationDisabled bool
}

var uuidPattern = regexp.MustCompile(`^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$`)

func secretValid(s string) bool {
	b, e := base64.RawURLEncoding.Strict().DecodeString(s)
	return e == nil && len(b) == 32
}

// publicOps work without a bearer token. Together with refresh they keep a tight
// per-route budget; bearer routes share a wider per-IP budget so that clients
// behind a shared NAT can still reload snapshots after every event.
var publicOps = map[string]bool{"preview": true, "pair.create": true, "pair.status": true, "pair.claim": true}

func (a *API) limited(l *ipLimiter, perRoute bool, next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		key, _, err := net.SplitHostPort(r.RemoteAddr)
		if err != nil {
			key = r.RemoteAddr
		}
		if perRoute {
			key += ":" + r.Pattern
		}
		if !l.allow(key, time.Now()) {
			rateLimited(w)
			return
		}
		next(w, r)
	}
}
func cloudError(w http.ResponseWriter, err error) {
	status, code := 500, "internal_error"
	switch {
	case errors.Is(err, cloud.ErrUnauthorized):
		unauthorized(w)
		return
	case errors.Is(err, cloud.ErrForbidden):
		status, code = 403, "forbidden"
	case errors.Is(err, cloud.ErrNotFound):
		status, code = 404, "not_found"
	case errors.Is(err, cloud.ErrConflict):
		status, code = 409, "conflict"
	case errors.Is(err, cloud.ErrInvalid):
		status, code = 400, "invalid_input"
	case errors.Is(err, cloud.ErrExpired):
		status, code = 410, "expired"
	case errors.Is(err, cloud.ErrLimited):
		rateLimited(w)
		return
	}
	writeError(w, status, code, code)
}
func (a *API) collaborationRoutes(mux *http.ServeMux) {
	routes := map[string]string{
		"GET /v1/spaces": "spaces.list", "POST /v1/spaces": "spaces.create",
		"GET /v1/spaces/{space}": "spaces.get", "PATCH /v1/spaces/{space}": "spaces.update", "DELETE /v1/spaces/{space}": "spaces.delete",
		"GET /v1/spaces/{space}/members": "members.list", "PATCH /v1/spaces/{space}/members/{id}": "members.rename", "DELETE /v1/spaces/{space}/members/{id}": "members.delete",
		"GET /v1/spaces/{space}/invitations": "invitations.list", "POST /v1/spaces/{space}/invitations": "invitations.create", "DELETE /v1/spaces/{space}/invitations/{id}": "invitations.delete",
		"POST /v1/spaces/{space}/members/{id}/recovery": "recovery.create",
		"GET /v1/spaces/{space}/pairings":               "pairings.list", "POST /v1/spaces/{space}/pairings/{id}/approve": "pairings.approve", "POST /v1/spaces/{space}/pairings/{id}/reject": "pairings.reject",
		"POST /v1/pairings/preview": "preview", "POST /v1/pairings": "pair.create", "GET /v1/pairings/{id}": "pair.status", "POST /v1/pairings/{id}/claim": "pair.claim",
	}
	for pattern, op := range routes {
		handler := func(w http.ResponseWriter, r *http.Request) { a.command(w, r, op) }
		if publicOps[op] {
			mux.HandleFunc(pattern, a.limited(a.publicLimiter, true, handler))
		} else {
			mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, handler))
		}
	}
	mux.HandleFunc("POST /v1/auth/refresh", a.limited(a.publicLimiter, true, a.refresh))
	mux.HandleFunc("GET /v1/events", a.limited(a.apiLimiter, false, a.events))
}
func (a *API) command(w http.ResponseWriter, r *http.Request, op string) {
	c := cloud.Command{Op: op, SpaceID: r.PathValue("space"), ID: r.PathValue("id"), PublicURL: a.options.PublicURL}
	for _, v := range []string{c.SpaceID, c.ID} {
		if v != "" && !uuidPattern.MatchString(v) {
			cloudError(w, cloud.ErrInvalid)
			return
		}
	}
	var digest []byte
	if len(r.Header.Values("Authorization")) > 0 {
		token := bearerToken(r)
		if token == "" {
			unauthorized(w)
			return
		}
		digest = auth.TokenHash(token)
	}
	switch op {
	case "spaces.create", "spaces.update":
		var in struct {
			Name    string `json:"name"`
			Palette int    `json:"palette"`
			Prompt  string `json:"prompt"`
			Version int64  `json:"version"`
		}
		if !decodeJSON(w, r, &in) {
			return
		}
		c.Name, c.Palette, c.Prompt, c.Version = in.Name, in.Palette, in.Prompt, in.Version
	case "members.rename", "pairings.approve":
		var in struct {
			Name string `json:"name"`
		}
		if !decodeJSON(w, r, &in) {
			return
		}
		c.Name = in.Name
	case "preview", "pair.create":
		var in struct {
			Secret        string `json:"invitation_token"`
			RequestSecret string `json:"request_secret"`
		}
		if !decodeJSON(w, r, &in) {
			return
		}
		if !secretValid(in.Secret) || (op == "pair.create" && !secretValid(in.RequestSecret)) {
			cloudError(w, cloud.ErrInvalid)
			return
		}
		c.Secret, c.RequestSecret = in.Secret, in.RequestSecret
	case "pair.status", "pair.claim":
		if len(r.Header.Values("X-Pairing-Secret")) != 1 {
			cloudError(w, cloud.ErrUnauthorized)
			return
		}
		c.RequestSecret = r.Header.Get("X-Pairing-Secret")
		if !secretValid(c.RequestSecret) {
			cloudError(w, cloud.ErrUnauthorized)
			return
		}
	case "recovery.create":
		c.Op = "invitations.create"
		c.RecoveryID = c.ID
	}
	result, err := a.store.Execute(r.Context(), digest, c)
	if err != nil {
		if !isDomainError(err) {
			a.logger.Error("collaboration failed", "operation", op)
		}
		cloudError(w, err)
		return
	}
	if result == nil {
		w.WriteHeader(204)
		return
	}
	status := 200
	if op == "spaces.create" || op == "invitations.create" || op == "recovery.create" {
		status = 201
	}
	writeJSON(w, status, result)
}
func isDomainError(err error) bool {
	return errors.Is(err, cloud.ErrUnauthorized) || errors.Is(err, cloud.ErrForbidden) || errors.Is(err, cloud.ErrNotFound) || errors.Is(err, cloud.ErrConflict) || errors.Is(err, cloud.ErrInvalid) || errors.Is(err, cloud.ErrExpired) || errors.Is(err, cloud.ErrLimited)
}
func (a *API) refresh(w http.ResponseWriter, r *http.Request) {
	var in struct {
		Token string `json:"refresh_token"`
	}
	if !decodeJSON(w, r, &in) {
		return
	}
	if !secretValid(in.Token) {
		unauthorized(w)
		return
	}
	t, err := a.store.Refresh(r.Context(), auth.TokenHash(in.Token))
	if err != nil {
		cloudError(w, err)
		return
	}
	writeJSON(w, 200, t)
}
func (a *API) events(w http.ResponseWriter, r *http.Request) {
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	digest := auth.TokenHash(token)
	authCtx, stopAuth := context.WithTimeout(r.Context(), 5*time.Second)
	p, err := a.store.Principal(authCtx, digest)
	stopAuth()
	if err != nil {
		cloudError(w, err)
		return
	}
	select {
	case a.streamSlots <- struct{}{}:
		defer func() { <-a.streamSlots }()
	default:
		rateLimited(w)
		return
	}
	rc := http.NewResponseController(w)
	if err = rc.SetWriteDeadline(time.Now().Add(10 * time.Second)); err != nil {
		cloudError(w, err)
		return
	}
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("X-Accel-Buffering", "no")
	ctx, cancel := context.WithDeadline(r.Context(), p.Expires)
	defer cancel()
	ticker := time.NewTicker(5 * time.Second)
	defer ticker.Stop()
	var previous [32]byte
	first := true
	for {
		changed := a.store.Changes()
		// Periodic revalidation is also the fallback for disconnected LISTEN clients.
		checkCtx, stop := context.WithTimeout(ctx, 5*time.Second)
		snapshot, e := a.store.Execute(checkCtx, digest, cloud.Command{Op: "spaces.list"})
		stop()
		if e != nil {
			if first {
				cloudError(w, e)
			}
			return
		}
		body, e := json.Marshal(snapshot)
		if e != nil {
			return
		}
		hash := sha256.Sum256(body)
		if err = rc.SetWriteDeadline(time.Now().Add(10 * time.Second)); err != nil {
			return
		}
		if first || hash != previous {
			_, err = fmt.Fprint(w, "event: changed\ndata: {}\n\n")
			previous = hash
			first = false
		} else {
			_, err = fmt.Fprint(w, ": heartbeat\n\n")
		}
		if err != nil {
			return
		}
		if err = rc.Flush(); err != nil {
			return
		}
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
		case <-changed:
		}
	}
}
