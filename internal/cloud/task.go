package cloud

import "time"

// A task on the server is an envelope and a content, like a note (note.go), without a part of its own for the
// text: the whole record is one unit, and the latest change of it wins.
//
// The envelope is ID, space and the three links the server keeps whole: project, note, parent task. Everything
// else (title, dates, priority, recurrence, habit, reminders, who it is for…) is Data, opaque to the server:
// docs/DATA.md.

// TaskState is a client's copy of a task, sent to synchronize it.
type TaskState struct {
	ID, SpaceID string
	// ProjectID, NoteID and ParentID are empty for none. The server saves a link empty when its target is not
	// there (docs/API.md, "Integrità").
	ProjectID, NoteID, ParentID string
	UpdatedAt                   time.Time
	BaseRevision                int64
	Data                        []byte
}

// Task is a task as the server holds it.
type Task struct {
	ID, SpaceID                 string
	ProjectID, NoteID, ParentID string
	UpdatedAt                   time.Time
	Revision                    int64
	// UpdatedBy is the membership, in the task's space, of who last changed it; empty when they are no longer a
	// member.
	UpdatedBy string
	Data      []byte
}

// MaxTaskLevels: a task and its subtasks. A subtask has no subtasks.
const MaxTaskLevels = 2

// TaskFault says what makes a task unusable on its own, as the `reason` of an `invalid` outcome, or "" when it is
// fine. The first that applies, in this order:
//
//	"updated_at"    UpdatedAt is zero
//	"base_revision" BaseRevision < 0
//	"data"          Data is not one JSON object, or is longer than l.TaskDataBytes
//	"parent_id"     ParentID is the task's own ID
//
// A link to something missing is not a fault: the task is saved without it.
func TaskFault(t TaskState, l Limits) string {
	switch {
	case t.UpdatedAt.IsZero():
		return "updated_at"
	case t.BaseRevision < 0:
		return "base_revision"
	case !jsonObject(t.Data, l.TaskDataBytes):
		return "data"
	case t.ParentID != "" && t.ParentID == t.ID:
		return "parent_id"
	}
	return ""
}
