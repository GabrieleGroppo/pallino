package cloud

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"time"
)

// Kind is a kind of synchronized content. Spaces are not one: they travel as a snapshot.
type Kind string

const (
	KindProject Kind = "project"
	KindNote    Kind = "note"
	KindTask    Kind = "task"
)

// SyncRequest is one POST /v1/sync: what the client changed, and where its pull is.
type SyncRequest struct {
	// Since is the last revision the client applied in full; Epoch the history that revision belongs to, empty
	// while the client has none; Page the cursor of the round in progress, empty at its first request.
	Since int64
	Epoch string
	Page  string

	// SyncSpaces is false when the request named neither spaces nor deleted spaces: the spaces are then only read.
	SyncSpaces    bool
	Spaces        []SpaceState
	DeletedSpaces []Tombstone

	Projects []ProjectState
	Notes    []NoteState
	Tasks    []TaskState
	Deleted  []Deletion

	// Limits are those the server enforces and announces (httpapi.Options.Limits): the size of a page of the
	// pull comes from here. The zero value means DefaultLimits.
	Limits Limits
}

// Deletion is a deletion made on a client.
type Deletion struct {
	Kind         Kind
	ID           string
	DeletedAt    time.Time
	BaseRevision int64
}

// ContentDeletion is a deletion as the server holds it: the tombstone of a record in the space it was last in, or
// left. SpaceID is empty only for a tombstone written before migration 009, which knows no space.
type ContentDeletion struct {
	Kind      Kind
	ID        string
	SpaceID   string
	DeletedAt time.Time
	Revision  int64
}

// What an outcome says happened to a write.
const (
	// OutcomeSettled: accepted, or it lost to a later state. Either way the outcome carries the record as it is.
	OutcomeSettled = "settled"
	// OutcomeInvalid: the record is unusable on its own; Reason names the field. Nothing was saved.
	OutcomeInvalid = "invalid"
	// OutcomeInvalidSpace: the caller is not a member of the record's space, or it does not exist.
	OutcomeInvalidSpace = "invalid_space"
	// OutcomeIDTaken (notes, tasks): the ID belongs to a record the caller can't see, or the write would create a
	// record whose ID lives in another space. The client gives its record a new ID.
	OutcomeIDTaken = "id_taken"
	// OutcomeTextRequired (notes): the write would create the note, or bring it back, and carried no text.
	OutcomeTextRequired = "text_required"
	// OutcomeForeignID (projects): the ID belongs to a project the caller can't see.
	OutcomeForeignID = "foreign_id"
	// OutcomeJoined (projects): the space already had a project by that name; the outcome carries that one.
	OutcomeJoined = "joined"
	// OutcomeNameTaken (projects): a rename onto another project's name; the outcome carries the current state.
	OutcomeNameTaken = "name_taken"
)

// SyncOutcome answers one attempted write, whether or not its record falls in the page of the pull. Exactly one
// of Project, Note, Task and Deleted is set when the server holds something for the ID and may show it.
type SyncOutcome struct {
	Kind     Kind
	ID, Code string
	// Reason says which field made a record invalid.
	Reason  string
	Project *Project
	Note    *Note
	Task    *Task
	Deleted *ContentDeletion
	// SavedVersion is the version in which the text of this write was kept when it did not become the note's.
	SavedVersion string
	// MissingBlobs are the images the note's text declares and the space does not hold, as hashes.
	MissingBlobs []string
}

// SyncDelta is the answer of one POST /v1/sync.
type SyncDelta struct {
	Epoch string
	// Revision is the account's head: the last revision that concerns it.
	Revision int64
	// Until is the head when the round started; NextSince the cursor to save: Since while More, Until when the
	// round is over. Page is the cursor to send back while More.
	Until, NextSince int64
	More             bool
	Page             string
	Projects         []Project
	Notes            []Note
	Tasks            []Task
	Deleted          []ContentDeletion
	Outcomes         []SyncOutcome
	Spaces           SyncResult
}

// Stage is a part of a round of pull. A round goes through them in order, so that a client always receives
// what a record refers to before the record: projects before the notes and tasks in them, notes before their
// tasks, tasks before their subtasks, and deletions last.
type Stage string

const (
	StageProjects Stage = "projects"
	StageNotes    Stage = "notes"
	StageTasks    Stage = "tasks"    // tasks without a parent
	StageSubtasks Stage = "subtasks" // tasks with a parent
	StageDeleted  Stage = "deleted"
)

// Stages is the order of a round.
var Stages = []Stage{StageProjects, StageNotes, StageTasks, StageSubtasks, StageDeleted}

// Page is where a round of pull is: the cursor a client sends back to get the next page. Inside a stage records
// are ordered by (revision as the caller sees it, Key), where Key is whatever makes the order total: the ID of a
// record, kind+ID+space of a deletion.
type Page struct {
	Until    int64
	Stage    Stage
	Revision int64
	Key      string
}

// String is the cursor as it travels: opaque to the client, base64url without padding of a compact JSON. It is
// not a secret and not signed: it only selects rows of who calls.
func (p Page) String() string {
	b, _ := json.Marshal(pageWire{p.Until, string(p.Stage), p.Revision, p.Key})
	return base64.RawURLEncoding.EncodeToString(b)
}

// pageWire is a Page as its cursor holds it.
type pageWire struct {
	Until    int64  `json:"u"`
	Stage    string `json:"s"`
	Revision int64  `json:"r"`
	Key      string `json:"k"`
}

// ParsePage reads a cursor back. Anything String could not have written is ErrInvalid: an unknown stage, a
// negative number, more than 512 characters.
func ParsePage(s string) (Page, error) {
	if s == "" || len(s) > 512 {
		return Page{}, ErrInvalid
	}
	b, err := base64.RawURLEncoding.Strict().DecodeString(s)
	if err != nil {
		return Page{}, ErrInvalid
	}
	d := json.NewDecoder(bytes.NewReader(b))
	d.DisallowUnknownFields()
	var w pageWire
	if d.Decode(&w) != nil || d.More() || w.Until < 0 || w.Revision < 0 {
		return Page{}, ErrInvalid
	}
	for _, stage := range Stages {
		if string(stage) == w.Stage {
			return Page{w.Until, stage, w.Revision, w.Key}, nil
		}
	}
	return Page{}, ErrInvalid
}
