package httpapi

import (
	"errors"
	"net/http"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// accountRoutes: registration, login, sessions, a forgotten password and the caller's own account.
func (a *API) accountRoutes(mux *http.ServeMux) {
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
	mux.HandleFunc("POST /v1/auth/refresh", a.limited(a.publicLimiter, true, a.refresh))
	mux.HandleFunc("POST /v1/auth/password/forgot", a.limited(a.publicLimiter, true, a.forgotPassword))
	mux.Handle("POST /v1/auth/password/reset", a.expensive(http.HandlerFunc(a.resetPassword)))
	mux.Handle("GET /v1/users/me", a.authenticated(a.me))
	mux.Handle("PATCH /v1/users/me", a.authenticated(a.updateProfile))
	mux.Handle("POST /v1/users/me/password", a.expensive(a.authenticated(a.changePassword)))
	mux.Handle("POST /v1/users/me/delete", a.expensive(a.authenticated(a.deleteAccount)))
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

// forgotPassword asks for a link to a new password, sent to the account's address. The answer is the same whether the
// account exists or not, and it does not wait to know.
func (a *API) forgotPassword(w http.ResponseWriter, r *http.Request) {
	if a.options.PasswordLinks == nil {
		cloudError(w, cloud.ErrDisabled)
		return
	}
	var input forgotPasswordRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	login := strings.ToLower(strings.TrimSpace(input.Email + input.Username))
	if (input.Email != "" && input.Username != "") || login == "" || len(login) > 254 || strings.ContainsRune(login, 0) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	if !a.options.PasswordLinks.Ask(login) {
		rateLimited(w)
		return
	}
	w.WriteHeader(http.StatusAccepted)
}

// resetPassword changes the password with the secret of a link. A password that is refused does not use the link up.
func (a *API) resetPassword(w http.ResponseWriter, r *http.Request) {
	var input resetPasswordRequest
	if !decodeJSON(w, r, &input) {
		return
	}
	if !secretValid(input.Token) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	if err := auth.ValidatePassword(input.New); err != nil {
		writeError(w, 400, "invalid_input", err.Error())
		return
	}
	err := a.store.ResetPassword(r.Context(), auth.TokenHash(input.Token), auth.HashPassword(input.New))
	if errors.Is(err, cloud.ErrGone) {
		cloudError(w, err)
		return
	}
	if err != nil {
		a.internalError(w, "reset_password")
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
