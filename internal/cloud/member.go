package cloud

import "time"

// The two roles of a membership. A space has exactly one owner, and it does not change in this phase.
const (
	RoleOwner  = "owner"
	RoleMember = "member"
)

// Action is something a member may want to do in a space.
type Action int

const (
	// ActContent: read, create, change and delete projects, notes, tasks and images, and read note versions.
	ActContent Action = iota
	// ActSeeMembers: list the members.
	ActSeeMembers
	// ActSpaceMeta: change name, palette and prompt.
	ActSpaceMeta
	// ActLook: choose the space's icon and colour for oneself alone. The owner can't: its choice is the space's
	// own palette, ActSpaceMeta.
	ActLook
	// ActInvite: create, list and revoke invitations.
	ActInvite
	// ActRemoveMember: take another member out.
	ActRemoveMember
	// ActDeleteSpace: delete the space for everyone.
	ActDeleteSpace
	// ActLeave: take oneself out. The owner can't: it deletes the space instead.
	ActLeave
	// ActRenameSelf: change one's own name in the space.
	ActRenameSelf
	// ActRenameOthers: change another member's name in the space.
	ActRenameOthers
)

// Can is the whole permission table (docs/API.md, "Chi può fare che cosa"). Any other role can do nothing.
func Can(role string, a Action) bool {
	switch role {
	case RoleOwner:
		return a != ActLeave && a != ActLook
	case RoleMember:
		return a == ActContent || a == ActSeeMembers || a == ActLook || a == ActLeave || a == ActRenameSelf
	}
	return false
}

// Member is one membership of a space. Its ID is what a task's `who` carries (docs/DATA.md): it names a person
// in this space, never an account across spaces.
type Member struct {
	ID       string // membership ID
	UserID   string
	Username string
	// Name is how the person is called in this space: the username until they change it.
	Name     string
	Role     string
	JoinedAt time.Time
}

// Invitation is a single-use link to join a space. The secret of its link is never stored nor listed: the server
// keeps its SHA-256.
type Invitation struct {
	ID        string
	SpaceID   string
	CreatedAt time.Time
	ExpiresAt time.Time
	// AcceptedBy is the username that used it, with AcceptedAt; both empty while it is pending. AcceptedBy is
	// empty too when that account was deleted since.
	AcceptedBy string
	AcceptedAt time.Time
	Revoked    bool
	// Expired: ExpiresAt is past by the database's clock.
	Expired bool
}

// InvitationPreview is what an account sees before accepting: where it is about to enter. It always names the
// owner, and never lists the other members.
type InvitationPreview struct {
	SpaceID       string
	SpaceName     string
	Palette       int
	OwnerUsername string
	OwnerName     string // the owner's name in the space
	Members       int
	ExpiresAt     time.Time
}
