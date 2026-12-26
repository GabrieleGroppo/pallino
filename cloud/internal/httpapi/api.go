// Package httpapi exposes the versioned account API using net/http.
package httpapi

import (
	"context"
	"log/slog"
	"net/http"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/blob"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino/cloud/internal/version"
)

// Store is everything the API asks of storage; *postgres.Store implements it. The first group are the accounts,
// sessions and the generic Execute of the first routes; each newer area has an interface of its own in store.go.
type Store interface {
	CreateUserWithUsername(context.Context, string, string, string, string, string) (auth.User, error)
	UpdateProfileUsername(context.Context, string, string, string, string) (auth.User, error)
	IssueSession(context.Context, string, string) (cloud.Tokens, error)
	Refresh(context.Context, []byte) (cloud.Tokens, error)
	Principal(context.Context, []byte) (cloud.Principal, error)
	Execute(context.Context, []byte, cloud.Command) (any, error)
	Changes() <-chan struct{}

	Ready(context.Context) error
	AccountByEmail(context.Context, string) (auth.Account, error)
	Authenticate(context.Context, []byte) (auth.Account, error)
	DeleteSession(context.Context, []byte) error
	ChangePassword(context.Context, string, string, string) error
	// ResetPassword changes the password of the account the link with that digest was sent to, and ends its sessions
	// and its links; cloud.ErrGone when the link doesn't work (any more).
	ResetPassword(ctx context.Context, digest []byte, newHash string) error
	DeleteUser(context.Context, string, string) error

	SharingStore
	ContentStore
	VersionStore
	BlobIndex
	KeyStore
	AgentStore
}

type Options struct {
	RegistrationDisabled bool
	PushProjectID        string
	// PublicURL is the origin invitation links start with (PUBLIC_URL), without a trailing slash.
	PublicURL string
	// PasswordLinks sends the link of who forgot their password; nil when the server is not configured to send mail
	// (no SMTP_HOST): asking for one is then 503 disabled, and capabilities say so.
	PasswordLinks PasswordLinks
	// Blobs keeps the files of the images; nil when the server is not configured for them (no BLOB_DIR): the blob
	// routes then answer 503 disabled, and capabilities say so.
	Blobs blob.Store
	// Limits are those the server enforces and announces; the zero value means cloud.DefaultLimits.
	Limits cloud.Limits
}

// PasswordLinks sends links for a new password; *recovery.Links implements it. Ask answers at once, without having
// looked for the account: false only when too many requests are waiting.
type PasswordLinks interface{ Ask(login string) bool }

type API struct {
	options       Options
	publicLimiter *ipLimiter
	apiLimiter    *ipLimiter
	streamSlots   chan struct{}
	store         Store
	logger        *slog.Logger
	dummyHash     string
	hashSlots     chan struct{}
	limiter       *ipLimiter
}

func New(store Store, logger *slog.Logger) http.Handler {
	return NewWithOptions(store, logger, Options{})
}
func NewWithOptions(store Store, logger *slog.Logger, options Options) http.Handler {
	if options.Limits == (cloud.Limits{}) {
		options.Limits = cloud.DefaultLimits
	}
	secret, _ := auth.NewToken()
	a := &API{options: options, publicLimiter: newIPLimiter(20), apiLimiter: newIPLimiter(300), streamSlots: make(chan struct{}, 128), store: store, logger: logger, dummyHash: auth.HashPassword(secret), hashSlots: make(chan struct{}, 4), limiter: newIPLimiter(20)}
	mux := http.NewServeMux()
	// One function per area registers its routes; each lives in the file of its handlers.
	mux.HandleFunc("GET /health/live", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok", "version": version.String()})
	})
	mux.HandleFunc("GET /health/ready", a.ready)
	a.accountRoutes(mux)
	a.spaceRoutes(mux)
	a.memberRoutes(mux)
	a.syncRoutes(mux)
	a.noteRoutes(mux)
	a.blobRoutes(mux)
	a.eventRoutes(mux)
	a.capabilityRoutes(mux)
	a.keyRoutes(mux)
	a.agentRoutes(mux)
	a.mcpRoutes(mux)
	a.openapiRoutes(mux)
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		if r.URL.Path == "/v1/events" {
			mux.ServeHTTP(w, r)
			return
		}
		timeout := requestTimeout
		if r.URL.Path == "/v1/sync" || isBlobPath(r.URL.Path) {
			// A round reads and writes up to Limits.BodyBytes and a page, an image up to Limits.BlobBytes: they get
			// a deadline of their own, and the connection's read and write deadlines are moved past it.
			timeout = syncTimeout
			rc := http.NewResponseController(w)
			_ = rc.SetReadDeadline(time.Now().Add(timeout))
			_ = rc.SetWriteDeadline(time.Now().Add(timeout + 5*time.Second))
		}
		ctx, cancel := context.WithTimeout(r.Context(), timeout)
		defer cancel()
		mux.ServeHTTP(w, r.WithContext(ctx))
	})
}

// The deadline of a request, and of POST /v1/sync and the images (docs/API.md, "Limiti e operatività").
const (
	requestTimeout = 10 * time.Second
	syncTimeout    = 60 * time.Second
)

func (a *API) ready(w http.ResponseWriter, r *http.Request) {
	ctx, cancel := context.WithTimeout(r.Context(), 2*time.Second)
	defer cancel()
	if a.store.Ready(ctx) != nil {
		writeError(w, http.StatusServiceUnavailable, "not_ready", "database unavailable or migrations missing")
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "ok"})
}
