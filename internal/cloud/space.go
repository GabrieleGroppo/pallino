package cloud

import "time"

// Space is always read through the caller's membership: Role and MembershipID are the caller's own.
type Space struct {
	ID   string
	Name string
	// Palette is the icon and colour the caller sees: their Look, or the space's own.
	Palette int
	// Look is what the caller chose for themselves; nil for the owner, whose choice is the space's own palette, and
	// for a member who never chose, who sees the owner's.
	Look         *Look
	Prompt       string
	Version      int64
	Role         string
	MembershipID string
	// UpdatedAt is when the space's own name, palette or prompt last changed: synchronization
	// keeps the latest change. A Look has its own time.
	UpdatedAt time.Time
	// Owner is the username of the owner's account. Members is everyone in the space, the caller included, owner
	// first and then by joining time. Both are filled wherever a space is returned.
	Owner   string
	Members []Member
}

// Look is the icon and colour a member gave a space for themselves: nobody else sees it. In the apps the two are one
// choice, the palette.
type Look struct {
	Palette   int
	UpdatedAt time.Time
}

// ValidPalette reports whether palette is one of the apps' eight. Migrations 002 and 017 check the same.
func ValidPalette(palette int) bool { return palette >= 0 && palette <= 7 }

// Valid reports whether a client can send this look: a palette, and when it was chosen.
func (l Look) Valid() bool { return ValidPalette(l.Palette) && !l.UpdatedAt.IsZero() }

// SpaceState is a client's copy of a space, sent to synchronize it.
type SpaceState struct {
	ID        string
	Name      string
	Palette   int
	Prompt    string
	UpdatedAt time.Time
	// Look is nil when the client has nothing to say about it, as earlier clients never do: Palette is then only
	// what it was shown, and never becomes a member's choice.
	Look *Look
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
