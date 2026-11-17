package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// DTOs of sharing: invitations and members.

// invitationCreatedDTO answers POST /v1/spaces/{space}/invitations: the only time the link exists.
type invitationCreatedDTO struct {
	ID        string    `json:"id"`
	Link      string    `json:"link"`
	ExpiresAt time.Time `json:"expires_at"`
}

// invitationDTO is an invitation in the owner's list. status is "pending", "accepted", "revoked" or "expired",
// in that order of precedence when more than one would apply (an accepted one never reads as expired).
// accepted_by and accepted_at are null unless it was accepted.
type invitationDTO struct {
	ID         string     `json:"id"`
	Status     string     `json:"status"`
	CreatedAt  time.Time  `json:"created_at"`
	ExpiresAt  time.Time  `json:"expires_at"`
	AcceptedBy *string    `json:"accepted_by"`
	AcceptedAt *time.Time `json:"accepted_at"`
}

// invitationTokenRequest is the body of POST /v1/invitations/preview: the secret after the # of the link.
type invitationTokenRequest struct {
	Token string `json:"token"`
}

// invitationAcceptRequest is the body of POST /v1/invitations/accept. name is optional.
type invitationAcceptRequest struct {
	Token string `json:"token"`
	Name  string `json:"name"`
}

// invitationPreviewDTO says where an invitation leads, before accepting it.
type invitationPreviewDTO struct {
	SpaceID   string          `json:"space_id"`
	SpaceName string          `json:"space_name"`
	Palette   int             `json:"palette"`
	Owner     previewOwnerDTO `json:"owner"`
	Members   int             `json:"members"`
	ExpiresAt time.Time       `json:"expires_at"`
	Server    string          `json:"server"`
}

type previewOwnerDTO struct {
	Username string `json:"username"`
	Name     string `json:"name"`
}

// memberDTO is a member in GET /v1/spaces/{space}/members. id is the membership: what a task's `who` carries.
type memberDTO struct {
	ID       string    `json:"id"`
	UserID   string    `json:"user_id"`
	Username string    `json:"username"`
	Name     string    `json:"name"`
	Role     string    `json:"role"`
	JoinedAt time.Time `json:"joined_at"`
}

// memberNameRequest is the body of PATCH /v1/spaces/{space}/members/{member}.
type memberNameRequest struct {
	Name string `json:"name"`
}

// spaceMemberDTO is a member inside a space of the snapshot of POST /v1/sync: enough to show who a task is for
// and who wrote something.
type spaceMemberDTO struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	Role string `json:"role"`
}

func invitationFrom(i cloud.Invitation) invitationDTO {
	out := invitationDTO{ID: i.ID, CreatedAt: i.CreatedAt.UTC(), ExpiresAt: i.ExpiresAt.UTC()}
	switch {
	case !i.AcceptedAt.IsZero():
		out.Status = "accepted"
		at := i.AcceptedAt.UTC()
		out.AcceptedAt = &at
		if i.AcceptedBy != "" {
			by := i.AcceptedBy
			out.AcceptedBy = &by
		}
	case i.Revoked:
		out.Status = "revoked"
	case i.Expired:
		out.Status = "expired"
	default:
		out.Status = "pending"
	}
	return out
}

func memberFrom(m cloud.Member) memberDTO {
	return memberDTO{m.ID, m.UserID, m.Username, m.Name, m.Role, m.JoinedAt.UTC()}
}
