// Package httpapi exposes the versioned account API using net/http.
package httpapi

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"mime"
	"net/http"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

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
	DeleteUser(context.Context, string, string) error
}

type Options struct {
	RegistrationDisabled bool
	PushProjectID        string
}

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
	secret, _ := auth.NewToken()
	a := &API{options: options, publicLimiter: newIPLimiter(20), apiLimiter: newIPLimiter(300), streamSlots: make(chan struct{}, 128), store: store, logger: logger, dummyHash: auth.HashPassword(secret), hashSlots: make(chan struct{}, 4), limiter: newIPLimiter(20)}
	mux := http.NewServeMux()
	a.spaceRoutes(mux)
	a.contentRoutes(mux)
	mux.HandleFunc("GET /health/live", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok"})
	})
	mux.HandleFunc("GET /health/ready", a.ready)
	mux.Handle("POST /v1/auth/register", a.expensive(http.HandlerFunc(a.register)))
	mux.Handle("POST /v1/auth/login", a.expensive(http.HandlerFunc(a.login)))
	mux.HandleFunc("POST /v1/auth/logout", func(w http.ResponseWriter, r *http.Request) {
		token := bearerToken(r)
		if token == "" {
			unauthorized(w)
			return
		}
		if _, err := a.store.Principal(r.Context(), auth.TokenHash(token)); err != nil {
			cloudError(w, err)
			return
		}
		a.logout(w, r, auth.Account{})
	})
	mux.Handle("GET /v1/users/me", a.authenticated(a.me))
	mux.Handle("PATCH /v1/users/me", a.authenticated(a.updateProfile))
	mux.Handle("POST /v1/users/me/password", a.expensive(a.authenticated(a.changePassword)))
	mux.Handle("POST /v1/users/me/delete", a.expensive(a.authenticated(a.deleteAccount)))
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		if r.URL.Path == "/v1/events" {
			mux.ServeHTTP(w, r)
			return
		}
		ctx, cancel := context.WithTimeout(r.Context(), 10*time.Second)
		defer cancel()
		mux.ServeHTTP(w, r.WithContext(ctx))
	})
}

func (a *API) ready(w http.ResponseWriter, r *http.Request) {
	ctx, cancel := context.WithTimeout(r.Context(), 2*time.Second)
	defer cancel()
	if a.store.Ready(ctx) != nil {
		writeError(w, http.StatusServiceUnavailable, "not_ready", "database unavailable or migrations missing")
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "ok"})
}

func (a *API) register(w http.ResponseWriter, r *http.Request) {
	if a.options.RegistrationDisabled {
		cloudError(w, cloud.ErrForbidden)
		return
	}
	var input registerRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	email, first, last, err := auth.NormalizeProfile(input.Email, input.FirstName, input.LastName)
	if err != nil {
		writeError(w, 400, "invalid_input", err.Error())
		return
	}
	if err := auth.ValidatePassword(input.Password); err != nil {
		writeError(w, 400, "invalid_input", err.Error())
		return
	}
	if input.Username != "" {
		input.Username, err = auth.NormalizeUsername(input.Username)
		if err != nil {
			writeError(w, 400, "invalid_input", err.Error())
			return
		}
	}
	user, err := a.store.CreateUserWithUsername(r.Context(), email, first, last, auth.HashPassword(input.Password), input.Username)
	if errors.Is(err, auth.ErrUsernameExists) {
		writeError(w, 409, "username_exists", "username already registered")
		return
	}
	if errors.Is(err, auth.ErrEmailExists) {
		writeError(w, 409, "email_exists", "email already registered")
		return
	}
	if err != nil {
		a.internalError(w, "register")
		return
	}
	writeJSON(w, http.StatusCreated, userFrom(user))
}

func (a *API) login(w http.ResponseWriter, r *http.Request) {
	var input loginRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	if input.Username != "" {
		if input.Email != "" {
			cloudError(w, cloud.ErrInvalid)
			return
		}
		input.Email = input.Username
	}
	if len(input.Email) > 254 || len(input.Password) > 1024 {
		invalidCredentials(w)
		return
	}
	account, err := a.store.AccountByEmail(r.Context(), strings.ToLower(strings.TrimSpace(input.Email)))
	if err != nil && !errors.Is(err, auth.ErrNotFound) {
		a.internalError(w, "login_lookup")
		return
	}
	hash := account.PasswordHash
	if errors.Is(err, auth.ErrNotFound) {
		hash = a.dummyHash
	}
	valid := auth.VerifyPassword(hash, input.Password)
	if !valid || err != nil {
		invalidCredentials(w)
		return
	}
	t, err := a.store.IssueSession(r.Context(), account.ID, account.PasswordHash)
	if errors.Is(err, auth.ErrInvalidCredentials) {
		invalidCredentials(w)
		return
	}
	if err != nil {
		a.internalError(w, "create_session")
		return
	}
	writeJSON(w, 200, loginResponseDTO{tokensFrom(t), userFrom(account.User)})
}

type accountHandler func(http.ResponseWriter, *http.Request, auth.Account)

func (a *API) authenticated(next accountHandler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		token := bearerToken(r)
		if token == "" {
			unauthorized(w)
			return
		}
		account, err := a.store.Authenticate(r.Context(), auth.TokenHash(token))
		if errors.Is(err, auth.ErrNotFound) {
			unauthorized(w)
			return
		}
		if err != nil {
			a.internalError(w, "authenticate")
			return
		}
		next(w, r, account)
	})
}

func bearerToken(r *http.Request) string {
	if len(r.Header.Values("Authorization")) != 1 {
		return ""
	}
	parts := strings.Fields(r.Header.Get("Authorization"))
	if len(parts) != 2 || !strings.EqualFold(parts[0], "Bearer") || len(parts[1]) != 43 {
		return ""
	}
	decoded, err := base64.RawURLEncoding.Strict().DecodeString(parts[1])
	if err != nil || len(decoded) != 32 {
		return ""
	}
	return parts[1]
}

func (a *API) logout(w http.ResponseWriter, r *http.Request, _ auth.Account) {
	if err := a.store.DeleteSession(r.Context(), auth.TokenHash(bearerToken(r))); err != nil {
		a.internalError(w, "logout")
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func (a *API) me(w http.ResponseWriter, r *http.Request, account auth.Account) {
	writeJSON(w, http.StatusOK, userFrom(account.User))
}

func (a *API) updateProfile(w http.ResponseWriter, r *http.Request, account auth.Account) {
	var input profileRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	first, last, username := account.FirstName, account.LastName, ""
	if input.FirstName != nil {
		first = *input.FirstName
	}
	if input.LastName != nil {
		last = *input.LastName
	}
	_, first, last, err := auth.NormalizeProfile(account.Email, first, last)
	if err != nil {
		writeError(w, 400, "invalid_input", err.Error())
		return
	}
	if input.Username != nil {
		username, err = auth.NormalizeUsername(*input.Username)
		if err != nil {
			cloudError(w, cloud.ErrInvalid)
			return
		}
	}
	user, err := a.store.UpdateProfileUsername(r.Context(), account.ID, first, last, username)
	if errors.Is(err, auth.ErrUsernameExists) {
		writeError(w, 409, "username_exists", "username already registered")
		return
	}
	if err != nil {
		a.internalError(w, "update_profile")
		return
	}
	writeJSON(w, 200, userFrom(user))
}

func (a *API) changePassword(w http.ResponseWriter, r *http.Request, account auth.Account) {
	var input passwordRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	if len(input.Current) > 1024 || !auth.VerifyPassword(account.PasswordHash, input.Current) {
		invalidCredentials(w)
		return
	}
	if err := auth.ValidatePassword(input.New); err != nil {
		writeError(w, 400, "invalid_input", err.Error())
		return
	}
	err := a.store.ChangePassword(r.Context(), account.ID, account.PasswordHash, auth.HashPassword(input.New))
	if errors.Is(err, auth.ErrInvalidCredentials) {
		invalidCredentials(w)
		return
	}
	if err != nil {
		a.internalError(w, "change_password")
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

// deleteAccount deletes the caller's account and everything it keeps, after
// checking the password again. It is a POST because a DELETE body has no
// defined meaning and some clients and proxies drop it.
func (a *API) deleteAccount(w http.ResponseWriter, r *http.Request, account auth.Account) {
	var input deleteAccountRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	if len(input.Password) > 1024 || !auth.VerifyPassword(account.PasswordHash, input.Password) {
		invalidCredentials(w)
		return
	}
	err := a.store.DeleteUser(r.Context(), account.ID, account.PasswordHash)
	if errors.Is(err, auth.ErrInvalidCredentials) {
		invalidCredentials(w)
		return
	}
	if err != nil {
		a.internalError(w, "delete_account")
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func decodeJSON(w http.ResponseWriter, r *http.Request, dst any) bool {
	return decodeJSONUpTo(w, r, dst, 16)
}

// decodeJSONUpTo reads one JSON object of at most limitKiB KiB.
func decodeJSONUpTo(w http.ResponseWriter, r *http.Request, dst any, limitKiB int64) bool {
	contentType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || contentType != "application/json" {
		writeError(w, 415, "unsupported_media_type", "Content-Type must be application/json")
		return false
	}
	r.Body = http.MaxBytesReader(w, r.Body, limitKiB*1024)
	decoder := json.NewDecoder(r.Body)
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(dst); err != nil {
		decodeError(w, err, limitKiB)
		return false
	}
	if err := decoder.Decode(new(any)); err != io.EOF {
		decodeError(w, err, limitKiB)
		return false
	}
	return true
}

func decodeError(w http.ResponseWriter, err error, limitKiB int64) {
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, 413, "body_too_large", fmt.Sprintf("request body exceeds %d KiB", limitKiB))
		return
	}
	writeError(w, 400, "invalid_json", "expected one JSON object with supported fields")
}

func writeJSON(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(body)
}

func writeError(w http.ResponseWriter, status int, code, message string) {
	writeJSON(w, status, map[string]any{"error": map[string]string{"code": code, "message": message}})
}

func unauthorized(w http.ResponseWriter) {
	w.Header().Set("WWW-Authenticate", `Bearer realm="pallino"`)
	writeError(w, 401, "unauthorized", "valid bearer token required")
}

func invalidCredentials(w http.ResponseWriter) {
	writeError(w, 401, "invalid_credentials", "invalid username, email or password")
}

func (a *API) internalError(w http.ResponseWriter, operation string) {
	// Database error strings can contain user input; keep them out of logs.
	a.logger.Error("request failed", "operation", operation)
	writeError(w, 500, "internal_error", "an internal error occurred")
}
