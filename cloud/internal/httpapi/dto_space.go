package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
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
	// Look is what the caller chose for themselves, and what palette then says; null for the owner and for a member
	// who never chose.
	Look *lookDTO `json:"look"`
}

// lookDTO is the icon and colour a member gave a space for themselves (cloud.Look).
type lookDTO struct {
	Palette   int       `json:"palette"`
	UpdatedAt time.Time `json:"updated_at"`
}

// lookInput is a lookDTO from a client. The palette is a pointer to tell 0 from a palette left out, which is
// refused: it would be a choice nobody made.
type lookInput struct {
	Palette   *int      `json:"palette"`
	UpdatedAt time.Time `json:"updated_at"`
}

// syncSpaceDTO is a client's copy of a space in POST /v1/spaces/sync.
type syncSpaceDTO struct {
	ID        string    `json:"id"`
	Name      string    `json:"name"`
	Palette   int       `json:"palette"`
	Prompt    string    `json:"prompt"`
	UpdatedAt time.Time `json:"updated_at"`
	// Look is absent or null when there is nothing to say about it. A client sends it only to a server that
	// announces sync.space_looks: an earlier one refuses a field it does not know.
	Look *lookInput `json:"look"`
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
	var look *lookDTO
	if s.Look != nil {
		look = &lookDTO{s.Look.Palette, s.Look.UpdatedAt.UTC()}
	}
	return spaceDTO{s.ID, s.Name, s.Palette, s.Prompt, s.Version, s.Role, s.MembershipID, s.UpdatedAt.UTC(), s.Owner, members, look}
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
		state := cloud.SpaceState{ID: s.ID, Name: s.Name, Palette: s.Palette, Prompt: s.Prompt, UpdatedAt: s.UpdatedAt}
		if s.Look != nil {
			state.Look = &cloud.Look{Palette: -1, UpdatedAt: s.Look.UpdatedAt}
			if s.Look.Palette != nil {
				state.Look.Palette = *s.Look.Palette
			}
		}
		spaces = append(spaces, state)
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
