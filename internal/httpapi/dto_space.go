package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// spaceInput is the body of POST /v1/spaces and PATCH /v1/spaces/{space}.
type spaceInput struct {
	Name    string `json:"name"`
	Palette int    `json:"palette"`
	Prompt  string `json:"prompt"`
	Version int64  `json:"version"`
}

// spaceDTO is a space as the caller sees it, through its membership.
type spaceDTO struct {
	ID           string    `json:"id"`
	Name         string    `json:"name"`
	Palette      int       `json:"palette"`
	Prompt       string    `json:"prompt"`
	Version      int64     `json:"version"`
	Role         string    `json:"role"`
	MembershipID string    `json:"membership_id"`
	UpdatedAt    time.Time `json:"updated_at"`
	// Owner is the owner's username; Members everyone in the space, owner first, then by joining time.
	Owner   string           `json:"owner"`
	Members []spaceMemberDTO `json:"members"`
}

// syncSpaceDTO is a client's copy of a space in POST /v1/spaces/sync.
type syncSpaceDTO struct {
	ID        string    `json:"id"`
	Name      string    `json:"name"`
	Palette   int       `json:"palette"`
	Prompt    string    `json:"prompt"`
	UpdatedAt time.Time `json:"updated_at"`
}

// tombstoneDTO is a space gone for the caller. In answers reason is "deleted", "removed" or "left"; in a request
// it is not read: a client only ever deletes.
type tombstoneDTO struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
	Reason    string    `json:"reason,omitempty"`
}

type syncRequestDTO struct {
	Spaces  []syncSpaceDTO `json:"spaces"`
	Deleted []tombstoneDTO `json:"deleted"`
}

type syncResponseDTO struct {
	Revision int64          `json:"revision"`
	Spaces   []spaceDTO     `json:"spaces"`
	Deleted  []tombstoneDTO `json:"deleted"`
	Rejected []string       `json:"rejected"`
}

func spaceFrom(s cloud.Space) spaceDTO {
	members := make([]spaceMemberDTO, 0, len(s.Members))
	for _, m := range s.Members {
		members = append(members, spaceMemberDTO{m.ID, m.Name, m.Role})
	}
	return spaceDTO{s.ID, s.Name, s.Palette, s.Prompt, s.Version, s.Role, s.MembershipID, s.UpdatedAt.UTC(), s.Owner, members}
}

func spacesFrom(list []cloud.Space) []spaceDTO {
	out := make([]spaceDTO, 0, len(list))
	for _, s := range list {
		out = append(out, spaceFrom(s))
	}
	return out
}

func (r syncRequestDTO) states() ([]cloud.SpaceState, []cloud.Tombstone) {
	spaces := make([]cloud.SpaceState, 0, len(r.Spaces))
	for _, s := range r.Spaces {
		spaces = append(spaces, cloud.SpaceState{ID: s.ID, Name: s.Name, Palette: s.Palette, Prompt: s.Prompt, UpdatedAt: s.UpdatedAt})
	}
	deleted := make([]cloud.Tombstone, 0, len(r.Deleted))
	for _, d := range r.Deleted {
		deleted = append(deleted, cloud.Tombstone{ID: d.ID, DeletedAt: d.DeletedAt})
	}
	return spaces, deleted
}

func syncResponseFrom(r cloud.SyncResult) syncResponseDTO {
	deleted := make([]tombstoneDTO, 0, len(r.Deleted))
	for _, d := range r.Deleted {
		reason := d.Reason
		if reason == "" {
			reason = cloud.GoneDeleted
		}
		deleted = append(deleted, tombstoneDTO{d.ID, d.DeletedAt.UTC(), reason})
	}
	rejected := append([]string{}, r.Rejected...)
	return syncResponseDTO{r.Revision, spacesFrom(r.Spaces), deleted, rejected}
}

// spaceResponse is the DTO of what a space operation returned.
func spaceResponse(result any) any {
	switch v := result.(type) {
	case cloud.Space:
		return spaceFrom(v)
	case []cloud.Space:
		return spacesFrom(v)
	case cloud.SyncResult:
		return syncResponseFrom(v)
	}
	return result
}
