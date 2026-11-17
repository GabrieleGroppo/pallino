package httpapi

import (
	"net/http"
	"strings"
	"unicode/utf8"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// memberRoutes: who is in a space, and how one gets in (docs/API.md, "Condivisione").
//
// Every handler here follows the same steps, the ones spaces.go already follows:
//  1. bearerToken, or 401;
//  2. path IDs through uuidPattern, or 400 invalid_input; they go to the store in lowercase;
//  3. decodeJSON of the body into its DTO (16 KiB), or the decoder's own answer;
//  4. what the domain can check without the database (a name, a secret's shape), or 400 invalid_input;
//  5. one call to a.store, with auth.TokenHash(token);
//  6. cloudError for a refusal, logging what isDomainError does not know; otherwise the DTO of the result.
func (a *API) memberRoutes(mux *http.ServeMux) {
	routes := map[string]http.HandlerFunc{
		"POST /v1/spaces/{space}/invitations":        a.createInvitation,
		"GET /v1/spaces/{space}/invitations":         a.listInvitations,
		"DELETE /v1/spaces/{space}/invitations/{id}": a.revokeInvitation,
		"POST /v1/invitations/preview":               a.previewInvitation,
		"POST /v1/invitations/accept":                a.acceptInvitation,
		"GET /v1/spaces/{space}/members":             a.listMembers,
		"PATCH /v1/spaces/{space}/members/{member}":  a.renameMember,
		"DELETE /v1/spaces/{space}/members/{member}": a.removeMember,
	}
	for pattern, handler := range routes {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, handler))
	}
}

// createInvitation: POST /v1/spaces/{space}/invitations, no body. The handler makes the secret (auth.NewToken:
// 32 random bytes, base64url, and their SHA-256), gives the store only the digest, and answers 201 with
// invitationCreatedDTO, whose link is Options.PublicURL + "/invite#" + secret. The secret is in the fragment, so
// it reaches no server log; it is never logged here either, and can't be read again.
func (a *API) createInvitation(w http.ResponseWriter, r *http.Request) {
	token, space, ok := a.inSpace(w, r)
	if !ok {
		return
	}
	secret, digest := auth.NewToken()
	inv, err := a.store.CreateInvitation(r.Context(), auth.TokenHash(token), space, digest, a.options.Limits)
	if err != nil {
		a.refuse(w, err, "invitation create")
		return
	}
	writeJSON(w, 201, invitationCreatedDTO{ID: inv.ID, Link: a.options.PublicURL + "/invite#" + secret, ExpiresAt: inv.ExpiresAt.UTC()})
}

// listInvitations: GET /v1/spaces/{space}/invitations. 200 with []invitationDTO, newest first.
func (a *API) listInvitations(w http.ResponseWriter, r *http.Request) {
	token, space, ok := a.inSpace(w, r)
	if !ok {
		return
	}
	list, err := a.store.Invitations(r.Context(), auth.TokenHash(token), space)
	if err != nil {
		a.refuse(w, err, "invitation list")
		return
	}
	out := make([]invitationDTO, 0, len(list))
	for _, i := range list {
		out = append(out, invitationFrom(i))
	}
	writeJSON(w, 200, out)
}

// revokeInvitation: DELETE /v1/spaces/{space}/invitations/{id}. 204.
func (a *API) revokeInvitation(w http.ResponseWriter, r *http.Request) {
	token, space, ok := a.inSpace(w, r)
	if !ok {
		return
	}
	id := r.PathValue("id")
	if !uuidPattern.MatchString(id) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	if err := a.store.RevokeInvitation(r.Context(), auth.TokenHash(token), space, strings.ToLower(id)); err != nil {
		a.refuse(w, err, "invitation revoke")
		return
	}
	w.WriteHeader(204)
}

// previewInvitation: POST /v1/invitations/preview with invitationTokenRequest. A token that secretValid refuses
// is 400 invalid_input. 200 with invitationPreviewDTO, whose server is Options.PublicURL.
func (a *API) previewInvitation(w http.ResponseWriter, r *http.Request) {
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	var in invitationTokenRequest
	if !decodeJSON(w, r, &in) {
		return
	}
	if !secretValid(in.Token) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	p, err := a.store.PreviewInvitation(r.Context(), auth.TokenHash(token), auth.TokenHash(in.Token))
	if err != nil {
		a.refuse(w, err, "invitation preview")
		return
	}
	writeJSON(w, 200, invitationPreviewDTO{SpaceID: p.SpaceID, SpaceName: p.SpaceName, Palette: p.Palette,
		Owner: previewOwnerDTO{p.OwnerUsername, p.OwnerName}, Members: p.Members, ExpiresAt: p.ExpiresAt.UTC(), Server: a.options.PublicURL})
}

// acceptInvitation: POST /v1/invitations/accept with invitationAcceptRequest. The name, when given, follows the
// rules of a space name (1–100 characters, no line break, trimmed). 200 with the spaceDTO of the space joined.
func (a *API) acceptInvitation(w http.ResponseWriter, r *http.Request) {
	token := bearerToken(r)
	if token == "" {
		unauthorized(w)
		return
	}
	var in invitationAcceptRequest
	if !decodeJSON(w, r, &in) {
		return
	}
	if !secretValid(in.Token) || (in.Name != "" && !memberName(in.Name)) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	space, err := a.store.AcceptInvitation(r.Context(), auth.TokenHash(token), auth.TokenHash(in.Token), strings.TrimSpace(in.Name), a.options.Limits)
	if err != nil {
		a.refuse(w, err, "invitation accept")
		return
	}
	writeJSON(w, 200, spaceFrom(space))
}

// listMembers: GET /v1/spaces/{space}/members. 200 with []memberDTO.
func (a *API) listMembers(w http.ResponseWriter, r *http.Request) {
	token, space, ok := a.inSpace(w, r)
	if !ok {
		return
	}
	list, err := a.store.Members(r.Context(), auth.TokenHash(token), space)
	if err != nil {
		a.refuse(w, err, "member list")
		return
	}
	out := make([]memberDTO, 0, len(list))
	for _, m := range list {
		out = append(out, memberFrom(m))
	}
	writeJSON(w, 200, out)
}

// renameMember: PATCH /v1/spaces/{space}/members/{member} with memberNameRequest. 204.
func (a *API) renameMember(w http.ResponseWriter, r *http.Request) {
	token, space, member, ok := a.inMember(w, r)
	if !ok {
		return
	}
	var in memberNameRequest
	if !decodeJSON(w, r, &in) {
		return
	}
	if !memberName(in.Name) {
		cloudError(w, cloud.ErrInvalid)
		return
	}
	if err := a.store.RenameMember(r.Context(), auth.TokenHash(token), space, member, strings.TrimSpace(in.Name)); err != nil {
		a.refuse(w, err, "member rename")
		return
	}
	w.WriteHeader(204)
}

// removeMember: DELETE /v1/spaces/{space}/members/{member}. 204, whether the owner removed someone or a member
// left.
func (a *API) removeMember(w http.ResponseWriter, r *http.Request) {
	token, space, member, ok := a.inMember(w, r)
	if !ok {
		return
	}
	if err := a.store.RemoveMember(r.Context(), auth.TokenHash(token), space, member); err != nil {
		a.refuse(w, err, "member remove")
		return
	}
	w.WriteHeader(204)
}

// inSpace reads the bearer token and the {space} of the path, or answers 401 or 400.
func (a *API) inSpace(w http.ResponseWriter, r *http.Request) (token, space string, ok bool) {
	space = r.PathValue("space")
	if !uuidPattern.MatchString(space) {
		cloudError(w, cloud.ErrInvalid)
		return "", "", false
	}
	if token = bearerToken(r); token == "" {
		unauthorized(w)
		return "", "", false
	}
	return token, strings.ToLower(space), true
}

// inMember is inSpace with the {member} of the path.
func (a *API) inMember(w http.ResponseWriter, r *http.Request) (token, space, member string, ok bool) {
	member = r.PathValue("member")
	if !uuidPattern.MatchString(member) {
		cloudError(w, cloud.ErrInvalid)
		return "", "", "", false
	}
	token, space, ok = a.inSpace(w, r)
	return token, space, strings.ToLower(member), ok
}

// refuse answers a refusal of the store, logging what is not one.
func (a *API) refuse(w http.ResponseWriter, err error, operation string) {
	if !isDomainError(err) {
		a.logger.Error("request failed", "operation", operation)
	}
	cloudError(w, err)
}

// memberName follows the rules of a space name: 1–100 characters once trimmed, no line break, no NUL.
func memberName(s string) bool {
	t := strings.TrimSpace(s)
	return utf8.ValidString(s) && t != "" && utf8.RuneCountInString(t) <= 100 && !strings.ContainsAny(s, "\x00\r\n")
}
