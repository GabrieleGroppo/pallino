package httpapi

import "net/http"

// memberRoutes: who is in a space, and how one gets in (docs/API.md, "Condivisione"). Phase 2.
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
func (a *API) createInvitation(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// listInvitations: GET /v1/spaces/{space}/invitations. 200 with []invitationDTO, newest first.
func (a *API) listInvitations(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// revokeInvitation: DELETE /v1/spaces/{space}/invitations/{id}. 204.
func (a *API) revokeInvitation(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// previewInvitation: POST /v1/invitations/preview with invitationTokenRequest. A token that secretValid refuses
// is 400 invalid_input. 200 with invitationPreviewDTO, whose server is Options.PublicURL.
func (a *API) previewInvitation(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// acceptInvitation: POST /v1/invitations/accept with invitationAcceptRequest. The name, when given, follows the
// rules of a space name (1–100 characters, no line break, trimmed). 200 with the spaceDTO of the space joined.
func (a *API) acceptInvitation(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// listMembers: GET /v1/spaces/{space}/members. 200 with []memberDTO.
func (a *API) listMembers(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// renameMember: PATCH /v1/spaces/{space}/members/{member} with memberNameRequest. 204.
func (a *API) renameMember(w http.ResponseWriter, r *http.Request) { notImplemented(w) }

// removeMember: DELETE /v1/spaces/{space}/members/{member}. 204, whether the owner removed someone or a member
// left.
func (a *API) removeMember(w http.ResponseWriter, r *http.Request) { notImplemented(w) }
