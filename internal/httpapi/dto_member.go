package httpapi

import "time"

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

// Phase 2 adds to two DTOs that exist (dto_space.go), wherever they are returned:
//
//	spaceDTO      Owner   string           `json:"owner"`    the owner's username
//	              Members []spaceMemberDTO `json:"members"`  owner first, then by joining time; never null
//	tombstoneDTO  Reason  string           `json:"reason"`   in answers: "deleted", "removed" or "left"
//
// In a request a tombstone's reason is not read: a client only ever deletes.
