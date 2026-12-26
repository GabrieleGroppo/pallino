package cloud

// Command is the generic command of the first routes (space REST, /v1/spaces/sync, devices): an Op name and the
// fields that Op reads. It is never decoded directly from an HTTP request.
//
// New areas do not add fields here: each has typed methods on the store (httpapi.SharingStore, ContentStore,
// VersionStore, BlobIndex) with typed requests such as SyncRequest. See docs/architecture.md, "Due modi di chiamare
// lo store".
type Command struct {
	Op, SpaceID  string
	Name, Prompt string
	Palette      int
	Version      int64
	DeviceToken  string
	// Spaces and Deleted are the client's state for spaces.sync.
	Spaces  []SpaceState
	Deleted []Tombstone
}
