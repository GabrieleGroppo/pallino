package httpapi

import (
	"encoding/json"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The contract of POST /v1/sync (docs/API.md, "Sincronizzazione"): spaces, projects, notes and tasks, with the
// ordered round of `until` and `page`.
//
// A link that is not there is null, never "": project_id, note_id, parent_id, updated_by.

// projectInput is a client's copy of a project. icon is the key of its icon, "" for none; absent or null, as
// earlier clients send it, the project keeps the icon it has. A client sends it only to a server that announces
// sync.project_icons: an earlier one refuses a field it does not know.
type projectInput struct {
	ID           string    `json:"id"`
	SpaceID      string    `json:"space_id"`
	Name         string    `json:"name"`
	Icon         *string   `json:"icon"`
	UpdatedAt    time.Time `json:"updated_at"`
	BaseRevision int64     `json:"base_revision"`
}

// projectDTO is a project as the server holds it. icon is null while no client that knows icons has written it:
// a client keeps the icon it has.
type projectDTO struct {
	ID        string    `json:"id"`
	SpaceID   string    `json:"space_id"`
	Name      string    `json:"name"`
	Icon      *string   `json:"icon"`
	UpdatedAt time.Time `json:"updated_at"`
	Revision  int64     `json:"revision"`
}

// roundRequest is the body of POST /v1/sync. Every list may be absent.
type roundRequest struct {
	Since int64  `json:"since"`
	Epoch string `json:"epoch"`
	// Page is the `page` of the previous answer while its `more` was true; absent at the first request of a round.
	Page          string          `json:"page"`
	Spaces        []syncSpaceDTO  `json:"spaces"`
	DeletedSpaces []tombstoneDTO  `json:"deleted_spaces"`
	Projects      []projectInput  `json:"projects"`
	Notes         []noteInput     `json:"notes"`
	Tasks         []taskInput     `json:"tasks"`
	Deleted       []deletionInput `json:"deleted"`
}

// noteInput is a client's copy of a note. updated_at and base_revision are those of its header (space, project,
// data); text is absent when the text did not change on this client.
type noteInput struct {
	ID           string          `json:"id"`
	SpaceID      string          `json:"space_id"`
	ProjectID    *string         `json:"project_id"`
	UpdatedAt    time.Time       `json:"updated_at"`
	BaseRevision int64           `json:"base_revision"`
	Data         json.RawMessage `json:"data"`
	Text         *noteTextInput  `json:"text"`
}

// noteTextInput is the text of a note as a client sends it; base_revision is the text_revision it was written
// from, 0 for a note the server never saw.
type noteTextInput struct {
	Title        string       `json:"title"`
	Body         string       `json:"body"`
	UpdatedAt    time.Time    `json:"updated_at"`
	BaseRevision int64        `json:"base_revision"`
	Blobs        []blobRefDTO `json:"blobs"`
}

// blobRefDTO is an image a note's text uses: "<sha256>.<ext>", its size in pixels and in bytes.
type blobRefDTO struct {
	File  string `json:"file"`
	W     int    `json:"w"`
	H     int    `json:"h"`
	Bytes int64  `json:"bytes"`
}

// taskInput is a client's copy of a task.
type taskInput struct {
	ID           string          `json:"id"`
	SpaceID      string          `json:"space_id"`
	ProjectID    *string         `json:"project_id"`
	NoteID       *string         `json:"note_id"`
	ParentID     *string         `json:"parent_id"`
	UpdatedAt    time.Time       `json:"updated_at"`
	BaseRevision int64           `json:"base_revision"`
	Data         json.RawMessage `json:"data"`
}

// deletionInput is a deletion made on the client. kind is "project", "note" or "task"; absent, it is "project",
// as before notes and tasks.
type deletionInput struct {
	Kind         string    `json:"kind"`
	ID           string    `json:"id"`
	DeletedAt    time.Time `json:"deleted_at"`
	BaseRevision int64     `json:"base_revision"`
}

// roundResponse answers POST /v1/sync. Every list is present, empty when there is nothing; page is "" when more
// is false.
type roundResponse struct {
	Epoch     string            `json:"epoch"`
	Revision  int64             `json:"revision"`
	Until     int64             `json:"until"`
	NextSince int64             `json:"next_since"`
	More      bool              `json:"more"`
	Page      string            `json:"page"`
	Spaces    syncResponseDTO   `json:"spaces"`
	Projects  []projectDTO      `json:"projects"`
	Notes     []noteDTO         `json:"notes"`
	Tasks     []taskDTO         `json:"tasks"`
	Deleted   []deletionDTO     `json:"deleted"`
	Outcomes  []roundOutcomeDTO `json:"outcomes"`
}

// noteDTO is a note as the server holds it. text is absent where the contract says it does not travel; client
// and server agree on that through text_revision.
type noteDTO struct {
	ID           string          `json:"id"`
	SpaceID      string          `json:"space_id"`
	ProjectID    *string         `json:"project_id"`
	UpdatedAt    time.Time       `json:"updated_at"`
	Revision     int64           `json:"revision"`
	UpdatedBy    *string         `json:"updated_by"`
	Data         json.RawMessage `json:"data"`
	TextRevision int64           `json:"text_revision"`
	Text         *noteTextDTO    `json:"text,omitempty"`
}

// noteTextDTO is the text of a note as the server holds it.
type noteTextDTO struct {
	Title     string       `json:"title"`
	Body      string       `json:"body"`
	UpdatedAt time.Time    `json:"updated_at"`
	UpdatedBy *string      `json:"updated_by"`
	Blobs     []blobRefDTO `json:"blobs"`
}

// taskDTO is a task as the server holds it.
type taskDTO struct {
	ID        string          `json:"id"`
	SpaceID   string          `json:"space_id"`
	ProjectID *string         `json:"project_id"`
	NoteID    *string         `json:"note_id"`
	ParentID  *string         `json:"parent_id"`
	UpdatedAt time.Time       `json:"updated_at"`
	Revision  int64           `json:"revision"`
	UpdatedBy *string         `json:"updated_by"`
	Data      json.RawMessage `json:"data"`
}

// deletionDTO is a deletion as the server holds it: the record is gone from space_id. space_id is null only for a
// deletion recorded before protocol 2, which knows no space.
type deletionDTO struct {
	Kind      string    `json:"kind"`
	ID        string    `json:"id"`
	SpaceID   *string   `json:"space_id"`
	DeletedAt time.Time `json:"deleted_at"`
	Revision  int64     `json:"revision"`
}

// roundOutcomeDTO answers one write. At most one of project, note, task and deleted is present.
type roundOutcomeDTO struct {
	Kind         string       `json:"kind"`
	ID           string       `json:"id"`
	Code         string       `json:"code"`
	Reason       string       `json:"reason,omitempty"`
	Project      *projectDTO  `json:"project,omitempty"`
	Note         *noteDTO     `json:"note,omitempty"`
	Task         *taskDTO     `json:"task,omitempty"`
	Deleted      *deletionDTO `json:"deleted,omitempty"`
	SavedVersion string       `json:"saved_version,omitempty"`
	MissingBlobs []string     `json:"missing_blobs,omitempty"`
}

func projectFrom(p cloud.Project) projectDTO {
	return projectDTO{p.ID, p.SpaceID, p.Name, p.Icon, p.UpdatedAt.UTC(), p.Revision}
}

func deletionFrom(d cloud.ContentDeletion) deletionDTO {
	out := deletionDTO{Kind: string(d.Kind), ID: d.ID, DeletedAt: d.DeletedAt.UTC(), Revision: d.Revision}
	if d.SpaceID != "" {
		space := d.SpaceID
		out.SpaceID = &space
	}
	return out
}

func linkFrom(id string) *string {
	if id == "" {
		return nil
	}
	return &id
}

func blobRefsFrom(refs []cloud.BlobRef) []blobRefDTO {
	out := make([]blobRefDTO, 0, len(refs))
	for _, b := range refs {
		out = append(out, blobRefDTO{b.File, b.W, b.H, b.Bytes})
	}
	return out
}

// noteFrom is a note as it travels: data as the server keeps it, the text only where the contract says.
func noteFrom(n cloud.Note) noteDTO {
	out := noteDTO{ID: n.ID, SpaceID: n.SpaceID, ProjectID: linkFrom(n.ProjectID), UpdatedAt: n.UpdatedAt.UTC(), Revision: n.Revision,
		UpdatedBy: linkFrom(n.UpdatedBy), Data: json.RawMessage(n.Data), TextRevision: n.TextRevision}
	if t := n.Text; t != nil {
		out.Text = &noteTextDTO{Title: t.Title, Body: t.Body, UpdatedAt: t.UpdatedAt.UTC(), UpdatedBy: linkFrom(t.UpdatedBy), Blobs: blobRefsFrom(t.Blobs)}
	}
	return out
}

// taskFrom is a task as it travels: its data as the server keeps it, a link that is not there as null.
func taskFrom(t cloud.Task) taskDTO {
	return taskDTO{ID: t.ID, SpaceID: t.SpaceID, ProjectID: linkFrom(t.ProjectID), NoteID: linkFrom(t.NoteID), ParentID: linkFrom(t.ParentID),
		UpdatedAt: t.UpdatedAt.UTC(), Revision: t.Revision, UpdatedBy: linkFrom(t.UpdatedBy), Data: json.RawMessage(t.Data)}
}

// roundFrom is the answer of POST /v1/sync.
func roundFrom(d cloud.SyncDelta) roundResponse {
	out := roundResponse{
		Epoch: d.Epoch, Revision: d.Revision, Until: d.Until, NextSince: d.NextSince, More: d.More, Page: d.Page,
		Spaces: syncResponseFrom(d.Spaces), Projects: []projectDTO{}, Notes: []noteDTO{}, Tasks: []taskDTO{},
		Deleted: []deletionDTO{}, Outcomes: []roundOutcomeDTO{},
	}
	if !d.More {
		out.Page = ""
	}
	for _, p := range d.Projects {
		out.Projects = append(out.Projects, projectFrom(p))
	}
	for _, n := range d.Notes {
		out.Notes = append(out.Notes, noteFrom(n))
	}
	for _, t := range d.Tasks {
		out.Tasks = append(out.Tasks, taskFrom(t))
	}
	for _, v := range d.Deleted {
		out.Deleted = append(out.Deleted, deletionFrom(v))
	}
	for _, v := range d.Outcomes {
		o := roundOutcomeDTO{Kind: string(v.Kind), ID: v.ID, Code: v.Code, Reason: v.Reason, SavedVersion: v.SavedVersion, MissingBlobs: v.MissingBlobs}
		if v.Project != nil {
			p := projectFrom(*v.Project)
			o.Project = &p
		}
		if v.Note != nil {
			n := noteFrom(*v.Note)
			o.Note = &n
		}
		if v.Task != nil {
			t := taskFrom(*v.Task)
			o.Task = &t
		}
		if v.Deleted != nil {
			gone := deletionFrom(*v.Deleted)
			o.Deleted = &gone
		}
		out.Outcomes = append(out.Outcomes, o)
	}
	return out
}
