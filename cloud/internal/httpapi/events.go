package httpapi

import (
	"context"
	"fmt"
	"net/http"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// eventRoutes: the stream that says something changed, GET /v1/events.
func (a *API) eventRoutes(mux *http.ServeMux) {
	mux.HandleFunc("GET /v1/events", a.limited(a.apiLimiter, false, a.events))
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
