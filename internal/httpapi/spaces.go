package httpapi

import (
	"context"
	"encoding/base64"
	"errors"
	"fmt"
	"net"
	"net/http"
	"regexp"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

var uuidPattern = regexp.MustCompile(`^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$`)

func secretValid(s string) bool {
	b, e := base64.RawURLEncoding.Strict().DecodeString(s)
	return e == nil && len(b) == 32
}

// Refresh works without a bearer token and keeps a tight per-route budget;
// bearer routes share a wider per-IP budget so that clients behind a shared
// NAT can still reload snapshots after every event.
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
	var reset cloud.ResetRequired
	if errors.As(err, &reset) {
		// The client keeps its data, forgets cursor and bases, and syncs from zero with this epoch.
		writeJSON(w, 409, map[string]any{"error": map[string]string{"code": "reset_required", "message": "reset_required"}, "epoch": reset.Epoch})
		return
	}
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
	}
	writeError(w, status, code, code)
}
func (a *API) spaceRoutes(mux *http.ServeMux) {
	routes := map[string]string{
		"GET /v1/spaces": "spaces.list", "POST /v1/spaces": "spaces.create",
		"GET /v1/spaces/{space}": "spaces.get", "PATCH /v1/spaces/{space}": "spaces.update", "DELETE /v1/spaces/{space}": "spaces.delete",
		"POST /v1/spaces/sync": "spaces.sync",
	}
	for pattern, op := range routes {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, func(w http.ResponseWriter, r *http.Request) { a.command(w, r, op) }))
	}
	mux.HandleFunc("POST /v1/auth/refresh", a.limited(a.publicLimiter, true, a.refresh))
	mux.HandleFunc("GET /v1/events", a.limited(a.apiLimiter, false, a.events))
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
func isDomainError(err error) bool {
	var reset cloud.ResetRequired
	return errors.As(err, &reset) || errors.Is(err, cloud.ErrUnauthorized) || errors.Is(err, cloud.ErrForbidden) || errors.Is(err, cloud.ErrNotFound) || errors.Is(err, cloud.ErrConflict) || errors.Is(err, cloud.ErrInvalid)
}
func (a *API) refresh(w http.ResponseWriter, r *http.Request) {
	var in refreshRequest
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
	writeJSON(w, 200, tokensFrom(t))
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
	ticker := time.NewTicker(25 * time.Second)
	defer ticker.Stop()
	var previous int64
	first := true
	for {
		changed := a.store.Changes()
		if targeted, ok := a.store.(interface{ ChangesFor(string) <-chan struct{} }); ok {
			changed = targeted.ChangesFor(p.UserID)
		}
		// Periodic revalidation is also the fallback for disconnected LISTEN clients.
		checkCtx, stop := context.WithTimeout(ctx, 5*time.Second)
		snapshot, e := a.store.Execute(checkCtx, digest, cloud.Command{Op: "account.revision"})
		stop()
		if e != nil {
			if first {
				cloudError(w, e)
			}
			return
		}
		revision, ok := snapshot.(int64)
		if !ok {
			return
		}
		if err = rc.SetWriteDeadline(time.Now().Add(10 * time.Second)); err != nil {
			return
		}
		if first || revision != previous {
			_, err = fmt.Fprintf(w, "event: changed\ndata: {\"revision\":%d}\n\n", revision)
			previous = revision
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
