package cloud

// Command is the generic command of the first routes (space REST, /v1/spaces/sync, devices, and /v1/sync until
// phase 1): an Op name and the fields that Op reads. It is never decoded directly from an HTTP request.
//
// New areas do not add fields here: each has typed methods on the store (httpapi.SharingStore, ContentStore,
// VersionStore, BlobIndex) with typed requests such as SyncRequest. See docs/architecture.md, "Due modi di chiamare
// lo store".
type Command struct {
	Op, SpaceID  string
	Name, Prompt string
	Palette      int
	Version      int64
	// Spaces and Deleted are the client's state for spaces.sync.
	Since int64
	// Epoch is the history the client's cursor belongs to; empty when it has none yet.
	Epoch          string
	Projects       []ProjectState
	ProjectDeleted []ProjectDeletion
	SyncSpaces     bool
	DeviceToken    string
	Spaces         []SpaceState
	Deleted        []Tombstone
}
