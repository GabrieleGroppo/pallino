package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

type projectInput struct {
	ID           string    `json:"id"`
	SpaceID      string    `json:"space_id"`
	Name         string    `json:"name"`
	UpdatedAt    time.Time `json:"updated_at"`
	BaseRevision int64     `json:"base_revision"`
}
type projectDeleteInput struct {
	ID           string    `json:"id"`
	DeletedAt    time.Time `json:"deleted_at"`
	BaseRevision int64     `json:"base_revision"`
}
type contentRequest struct {
	Since         int64                `json:"since"`
	Epoch         string               `json:"epoch"`
	Projects      []projectInput       `json:"projects"`
	Deleted       []projectDeleteInput `json:"deleted"`
	Spaces        []syncSpaceDTO       `json:"spaces"`
	DeletedSpaces []tombstoneDTO       `json:"deleted_spaces"`
}
type projectDTO struct {
	ID        string    `json:"id"`
	SpaceID   string    `json:"space_id"`
	Name      string    `json:"name"`
	UpdatedAt time.Time `json:"updated_at"`
	Revision  int64     `json:"revision"`
}
type contentDeletionDTO struct {
	ID        string    `json:"id"`
	DeletedAt time.Time `json:"deleted_at"`
	Revision  int64     `json:"revision"`
}
type outcomeDTO struct {
	ID      string              `json:"id"`
	Code    string              `json:"code"`
	Reason  string              `json:"reason,omitempty"`
	Project *projectDTO         `json:"project,omitempty"`
	Deleted *contentDeletionDTO `json:"deleted,omitempty"`
}
type deltaDTO struct {
	Epoch     string               `json:"epoch"`
	Revision  int64                `json:"revision"`
	NextSince int64                `json:"next_since"`
	More      bool                 `json:"more"`
	Projects  []projectDTO         `json:"projects"`
	Deleted   []contentDeletionDTO `json:"deleted"`
	Outcomes  []outcomeDTO         `json:"outcomes"`
	Spaces    syncResponseDTO      `json:"spaces"`
}

func projectFrom(p cloud.Project) projectDTO {
	return projectDTO{p.ID, p.SpaceID, p.Name, p.UpdatedAt.UTC(), p.Revision}
}
func deltaFrom(d cloud.SyncDelta) deltaDTO {
	out := deltaDTO{Epoch: d.Epoch, Revision: d.Revision, NextSince: d.NextSince, More: d.More, Projects: []projectDTO{}, Deleted: []contentDeletionDTO{}, Outcomes: []outcomeDTO{}, Spaces: syncResponseFrom(d.Spaces)}
	for _, p := range d.Projects {
		out.Projects = append(out.Projects, projectFrom(p))
	}
	for _, v := range d.Deleted {
		out.Deleted = append(out.Deleted, contentDeletionDTO{v.ID, v.DeletedAt.UTC(), v.Revision})
	}
	for _, v := range d.Outcomes {
		o := outcomeDTO{ID: v.ID, Code: v.Code, Reason: v.Reason}
		if v.Project != nil {
			p := projectFrom(*v.Project)
			o.Project = &p
		}
		if v.Deleted != nil {
			o.Deleted = &contentDeletionDTO{v.Deleted.ID, v.Deleted.DeletedAt.UTC(), v.Deleted.Revision}
		}
		out.Outcomes = append(out.Outcomes, o)
	}
	return out
}
