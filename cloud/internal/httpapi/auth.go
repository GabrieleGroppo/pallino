package httpapi

import (
	"encoding/base64"
	"errors"
	"net/http"
	"regexp"
	"strings"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
)

var uuidPattern = regexp.MustCompile(`^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$`)

func secretValid(s string) bool {
	b, e := base64.RawURLEncoding.Strict().DecodeString(s)
	return e == nil && len(b) == 32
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
