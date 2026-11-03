package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// DTOs of API v1: handlers decode requests into them and encode responses
// from them. The domain types of internal/cloud carry no JSON, so the HTTP
// contract and the stored model can change apart.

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
}

// syncSpaceDTO is a client's copy of a space in POST /v1/spaces/sync.
type syncSpaceDTO struct {
	ID        string    `json:"id"`
	Name      string    `json:"name"`
	Palette   int       `json:"palette"`
	Prompt    string    `json:"prompt"`
	UpdatedAt time.Time `json:"updated_at"`
}

type tombstoneDTO struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
}

type syncRequestDTO struct {
	Spaces  []syncSpaceDTO `json:"spaces"`
	Deleted []tombstoneDTO `json:"deleted"`
}

type syncResponseDTO struct {
	Spaces   []spaceDTO     `json:"spaces"`
	Deleted  []tombstoneDTO `json:"deleted"`
	Rejected []string       `json:"rejected"`
}

func spaceFrom(s cloud.Space) spaceDTO {
	return spaceDTO{s.ID, s.Name, s.Palette, s.Prompt, s.Version, s.Role, s.MembershipID, s.UpdatedAt.UTC()}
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
		deleted = append(deleted, tombstoneDTO{d.ID, d.DeletedAt.UTC()})
	}
	rejected := append([]string{}, r.Rejected...)
	return syncResponseDTO{spacesFrom(r.Spaces), deleted, rejected}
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
