package httpapi

import (
	"net"
	"net/http"
	"sync"
	"time"
)

type attempts struct {
	count int
	reset time.Time
}
type ipLimiter struct {
	mu        sync.Mutex
	max       int
	entries   map[string]attempts
	nextSweep time.Time
}

// newIPLimiter allows max requests per key in each one-minute window.
func newIPLimiter(max int) *ipLimiter {
	return &ipLimiter{max: max, entries: make(map[string]attempts)}
}

func (l *ipLimiter) allow(ip string, now time.Time) bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	if !now.Before(l.nextSweep) {
		for ip, entry := range l.entries {
			if !now.Before(entry.reset) {
				delete(l.entries, ip)
			}
		}
		l.nextSweep = now.Add(time.Minute)
	}
	entry, exists := l.entries[ip]
	if !exists || !now.Before(entry.reset) {
		if !exists && len(l.entries) >= 10000 {
			return false
		}
		entry = attempts{reset: now.Add(time.Minute)}
	}
	if entry.count >= l.max {
		return false
	}
	entry.count++
	l.entries[ip] = entry
	return true
}

func (a *API) expensive(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		ip, _, err := net.SplitHostPort(r.RemoteAddr)
		if err != nil {
			ip = r.RemoteAddr
		}
		// Forwarded headers are untrusted. Deployments behind a proxy need an
		// edge limiter or explicit trusted-proxy configuration before scaling.
		if !a.limiter.allow(ip, time.Now()) {
			rateLimited(w)
			return
		}
		select {
		case a.hashSlots <- struct{}{}:
			defer func() { <-a.hashSlots }()
			next.ServeHTTP(w, r)
		default:
			rateLimited(w)
		}
	})
}

func rateLimited(w http.ResponseWriter) {
	w.Header().Set("Retry-After", "60")
	writeError(w, 429, "rate_limited", "too many authentication requests; retry later")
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
