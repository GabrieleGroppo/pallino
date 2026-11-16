package httpapi

import (
	"encoding/json"
	"time"
)

// The contract of POST /v1/sync with notes, tasks and the ordered round (docs/API.md, "Sincronizzazione").
//
// Nothing uses these types yet: the handler still speaks contentRequest and deltaDTO of dto_sync.go, the
// contract of projects alone. Phase 1 makes sync.go decode roundRequest and answer roundResponse, deletes
// contentRequest, projectDeleteInput, deltaDTO, outcomeDTO and contentDeletionDTO, and moves what is left here
// into dto_sync.go. projectInput and projectDTO stay as they are.
//
// A link that is not there is null, never "": project_id, note_id, parent_id, updated_by.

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

// deletionDTO is a deletion as the server holds it: the record is gone from space_id.
type deletionDTO struct {
	Kind      string    `json:"kind"`
	ID        string    `json:"id"`
	SpaceID   string    `json:"space_id"`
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
