package cloud

import "time"

// Space is always read through the caller's membership: Role and MembershipID are the caller's own.
type Space struct {
	ID           string
	Name         string
	Palette      int
	Prompt       string
	Version      int64
	Role         string
	MembershipID string
	// UpdatedAt is when name, palette or prompt last changed: synchronization
	// keeps the latest change.
	UpdatedAt time.Time
	// Owner is the username of the owner's account. Members is everyone in the space, the caller included, owner
	// first and then by joining time. Both are filled only in the snapshot of POST /v1/sync (phase 2).
	Owner   string
	Members []Member
}

// SpaceState is a client's copy of a space, sent to synchronize it.
type SpaceState struct {
	ID        string
	Name      string
	Palette   int
	Prompt    string
	UpdatedAt time.Time
}

// Why a space is gone for an account.
const (
	GoneDeleted = "deleted" // the owner deleted it (or deleted their account)
	GoneRemoved = "removed" // the owner removed this account from it
	GoneLeft    = "left"    // this account left it
)

// Tombstone records that a space is gone for an account, so that devices still holding
// it learn about it instead of uploading it again. Reason is one of the Gone constants; empty reads as GoneDeleted.
type Tombstone struct {
	ID        string
	DeletedAt time.Time
	Reason    string
}

// SyncResult is the account's state after a synchronization: live spaces,
// tombstones and the IDs that belong to another account.
type SyncResult struct {
	Revision int64
	Spaces   []Space
	Deleted  []Tombstone
	Rejected []string
}
