package cloud

import "time"

// Project revisions are server cursors; timestamps decide only concurrent edits.
type ProjectState struct {
	ID, SpaceID, Name string
	UpdatedAt         time.Time
	BaseRevision      int64
}

// ProjectDeletion is a project deletion as Command carries it. Phase 1 replaces it with Deletion{Kind: KindProject}.
type ProjectDeletion struct {
	ID           string
	DeletedAt    time.Time
	BaseRevision int64
}

// Project is a project as the server holds it. It is typed, unlike notes and tasks: the server joins projects by
// name, so it has to read the name.
type Project struct {
	ID, SpaceID, Name string
	UpdatedAt         time.Time
	Revision          int64
}
