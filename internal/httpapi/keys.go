package httpapi

import (
	"errors"
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// keyRoutes: the API keys of an account, managed with a session (docs/API.md, "Chiavi API"). A key is for a
// program that acts for the account (an MCP server, a script) through /v1/agent/... (agent.go): it never opens
// these routes, nor any other route of a session.
//
// Making a key, and changing what it may do, ask for the password again, like deleting the account: a key outlives
// the session that makes it, and an access token that leaked must not become a credential that lasts.
func (a *API) keyRoutes(mux *http.ServeMux) {
	mux.Handle("POST /v1/keys", a.expensive(a.authenticated(a.createKey)))
	mux.Handle("PATCH /v1/keys/{key}", a.expensive(a.authenticated(a.updateKey)))
	mux.HandleFunc("GET /v1/keys", a.limited(a.apiLimiter, false, a.listKeys))
	mux.HandleFunc("DELETE /v1/keys/{key}", a.limited(a.apiLimiter, false, a.revokeKey))
}

// keyPrefix starts the secret of every key: it tells a key from a session's token at a glance, for a person and
// for a secret scanner. What follows is a token of auth.NewToken, 43 characters of base64url.
const keyPrefix = "pallino_"

// apiKey is the key of the Authorization header, prefix included, or "" when there is none of that shape: a
// session's token is not a key, and a key is not a session's token (bearerToken).
func apiKey(r *http.Request) string {
	if len(r.Header.Values("Authorization")) != 1 {
		return ""
	}
	parts := strings.Fields(r.Header.Get("Authorization"))
	if len(parts) != 2 || !strings.EqualFold(parts[0], "Bearer") || !strings.HasPrefix(parts[1], keyPrefix) || !secretValid(strings.TrimPrefix(parts[1], keyPrefix)) {
		return ""
	}
	return parts[1]
}

// passwordOK is the check of the password a route asks for again, against the account loaded by authenticated.
func passwordOK(w http.ResponseWriter, account auth.Account, password string) bool {
	if len(password) > 1024 || !auth.VerifyPassword(account.PasswordHash, password) {
		invalidCredentials(w)
		return false
	}
	return true
}

// refuseKey is refuse for the routes that ask for the password: a password changed meanwhile is 401
// invalid_credentials.
func (a *API) refuseKey(w http.ResponseWriter, err error, operation string) {
	if errors.Is(err, auth.ErrInvalidCredentials) {
		invalidCredentials(w)
		return
	}
	a.refuse(w, err, operation)
}

// createKey: POST /v1/keys. The body is createKeyRequest: the name (1–100 characters, no line break), the
// password, an optional expiry and the grants. 201 with keyCreatedDTO: the key, and its secret, which the server
// does not keep and never shows again. In this order: 401 for a wrong password; 400 with the field for a name or
// grants that are not valid; then the store: 400 expires_at, 404 for a granted space the account is not in, 409
// too_many_keys.
func (a *API) createKey(w http.ResponseWriter, r *http.Request, account auth.Account) {
	var in createKeyRequest
	if !decodeJSONUpTo(w, r, &in, 64) {
		return
	}
	if !passwordOK(w, account, in.Password) {
		return
	}
	if !memberName(in.Name) {
		cloudError(w, cloud.InvalidField{Field: "name"})
		return
	}
	grants, err := grantsFrom(in.Grants)
	if err != nil {
		cloudError(w, err)
		return
	}
	k := cloud.APIKey{Name: strings.TrimSpace(in.Name), Grants: grants}
	if in.ExpiresAt != nil {
		k.ExpiresAt = in.ExpiresAt.UTC()
	}
	secret, _ := auth.NewToken()
	secret = keyPrefix + secret
	created, err := a.store.CreateAPIKey(r.Context(), auth.TokenHash(bearerToken(r)), account.PasswordHash, k, auth.TokenHash(secret), a.options.Limits)
	if err != nil {
		a.refuseKey(w, err, "key create")
		return
	}
	writeJSON(w, 201, keyCreatedDTO{keyDTO: keyFrom(created), Secret: secret})
}

// listKeys: GET /v1/keys. 200 with []keyDTO, newest first.
func (a *API) listKeys(w http.ResponseWriter, r *http.Request) {
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	list, err := a.store.APIKeys(r.Context(), auth.TokenHash(token))
	if err != nil {
		a.refuse(w, err, "key list")
		return
	}
	out := make([]keyDTO, 0, len(list))
	for _, k := range list {
		out = append(out, keyFrom(k))
	}
	writeJSON(w, 200, out)
}

// updateKey: PATCH /v1/keys/{key}. The body is updateKeyRequest: a name renames; grants replaces every grant and
// asks for the password. 200 with the key as it now is.
func (a *API) updateKey(w http.ResponseWriter, r *http.Request, account auth.Account) {
	id := r.PathValue("key")
	if !uuidPattern.MatchString(id) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	var in updateKeyRequest
	if !decodeJSONUpTo(w, r, &in, 64) {
		return
	}
	if in.Grants != nil && !passwordOK(w, account, in.Password) {
		return
	}
	if in.Name != nil {
		if !memberName(*in.Name) {
			cloudError(w, cloud.InvalidField{Field: "name"})
			return
		}
		name := strings.TrimSpace(*in.Name)
		in.Name = &name
	}
	var grants *[]cloud.KeyGrant
	if in.Grants != nil {
		list, err := grantsFrom(*in.Grants)
		if err != nil {
			cloudError(w, err)
			return
		}
		grants = &list
	}
	k, err := a.store.UpdateAPIKey(r.Context(), auth.TokenHash(bearerToken(r)), account.PasswordHash, strings.ToLower(id), in.Name, grants)
	if err != nil {
		a.refuseKey(w, err, "key update")
		return
	}
	writeJSON(w, 200, keyFrom(k))
}

// revokeKey: DELETE /v1/keys/{key}. 204; the key's next request is 401.
func (a *API) revokeKey(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("key")
	if !uuidPattern.MatchString(id) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	if err := a.store.RevokeAPIKey(r.Context(), auth.TokenHash(token), strings.ToLower(id)); err != nil {
		a.refuse(w, err, "key revoke")
		return
	}
	w.WriteHeader(204)
}
