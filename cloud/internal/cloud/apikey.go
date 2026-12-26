package cloud

import "time"

// An API key lets a program act for its account (an MCP server, a script) within what the account granted it: for
// each space, which kinds of content, and for each kind which actions (docs/API.md, "Chiavi API"). A key never
// reaches more than its account does: a grant hangs on the account's membership of the space, and the role still
// has the last word (Can).

// KeyAction is something a key may do with one kind of content in one space.
type KeyAction string

const (
	// KeyRead: list and read the records of the kind.
	KeyRead KeyAction = "read"
	// KeyCreate: make new records of the kind.
	KeyCreate KeyAction = "create"
	// KeyEdit: notes, their title and body; tasks, everything but done and the dates (KeyComplete, KeyReschedule).
	KeyEdit KeyAction = "edit"
	// KeyOrganize (notes): pinned, archived, tags and project.
	KeyOrganize KeyAction = "organize"
	// KeyRename (projects): change the name.
	KeyRename KeyAction = "rename"
	// KeyComplete (tasks): mark done, or to do again. A recurring task completes its occurrence and comes back on
	// its next date, as in the app.
	KeyComplete KeyAction = "complete"
	// KeyReschedule (tasks): due, time, deadline and deadline time.
	KeyReschedule KeyAction = "reschedule"
	// KeyDelete: delete records of the kind.
	KeyDelete KeyAction = "delete"
)

// KeyKinds are the kinds a key may be granted, in the order they are listed.
var KeyKinds = []Kind{KindProject, KindNote, KindTask}

// KeyActions is the vocabulary of grants: the actions each kind knows, in the order they are listed. GET
// /v1/capabilities announces it.
var KeyActions = map[Kind][]KeyAction{
	KindProject: {KeyRead, KeyCreate, KeyRename, KeyDelete},
	KindNote:    {KeyRead, KeyCreate, KeyEdit, KeyOrganize, KeyDelete},
	KindTask:    {KeyRead, KeyCreate, KeyEdit, KeyComplete, KeyReschedule, KeyDelete},
}

// MaxKeyGrants is how many spaces one key may be granted.
const MaxKeyGrants = 100

// KeyGrant is what a key may do in one space: for each kind, its actions. A kind with no actions is not granted.
type KeyGrant struct {
	SpaceID string
	Actions map[Kind][]KeyAction
}

// Allows reports whether the grant lists action a for kind.
func (g KeyGrant) Allows(kind Kind, a KeyAction) bool {
	for _, have := range g.Actions[kind] {
		if have == a {
			return true
		}
	}
	return false
}

// Canonical is the grant with its kinds and actions in the order of KeyActions, and the kinds without actions left
// out: what the store keeps and lists. It assumes GrantsFault found nothing.
func (g KeyGrant) Canonical() KeyGrant {
	out := KeyGrant{SpaceID: g.SpaceID, Actions: map[Kind][]KeyAction{}}
	for _, kind := range KeyKinds {
		for _, a := range KeyActions[kind] {
			if g.Allows(kind, a) {
				out.Actions[kind] = append(out.Actions[kind], a)
			}
		}
	}
	return out
}

// GrantsFault says what makes the grants of a key unusable, as the field of a 400, or "" when they are fine. The
// first that applies, in this order:
//
//	"grants"  more than MaxKeyGrants, a space twice, or a space without a single action
//	"actions" a kind that can't be granted, an action its kind does not know, an action twice, or an action other
//	          than read and create without read on the same kind: who changes or deletes a record sees it
//
// A key may have no grants at all: it reaches nothing until they are given. The spaces themselves are the store's
// to check: one the account is not in is ErrNotFound.
func GrantsFault(grants []KeyGrant) string {
	if len(grants) > MaxKeyGrants {
		return "grants"
	}
	seen := map[string]bool{}
	for _, g := range grants {
		any := false
		for _, actions := range g.Actions {
			any = any || len(actions) > 0
		}
		if seen[g.SpaceID] || !any {
			return "grants"
		}
		seen[g.SpaceID] = true
	}
	for _, g := range grants {
		for kind, actions := range g.Actions {
			known, ok := KeyActions[kind]
			if !ok {
				return "actions"
			}
			twice := map[KeyAction]bool{}
			for _, a := range actions {
				if twice[a] || !contains(known, a) || (a != KeyRead && a != KeyCreate && !g.Allows(kind, KeyRead)) {
					return "actions"
				}
				twice[a] = true
			}
		}
	}
	return ""
}

func contains(list []KeyAction, a KeyAction) bool {
	for _, have := range list {
		if have == a {
			return true
		}
	}
	return false
}

// APIKey is a key as its account sees it. Its secret is never kept: the server holds its SHA-256, and the secret
// exists only in the answer that creates the key.
type APIKey struct {
	ID, Name  string
	CreatedAt time.Time
	// ExpiresAt is zero for a key that does not expire; LastUsedAt is zero for a key never used.
	ExpiresAt  time.Time
	LastUsedAt time.Time
	// Expired: ExpiresAt is past by the database's clock. An expired key is listed until it is revoked.
	Expired bool
	// Grants are those whose spaces the account is still in, in the order the spaces were joined.
	Grants []KeyGrant
}

// KeyAccess is who a key speaks for and what it may do, read at the start of each of its requests inside the
// request's transaction: a key revoked, or an account that left a space, stop it at once.
type KeyAccess struct {
	KeyID, UserID string
	// Spaces are the spaces the key reaches, by ID: granted, and the account still a member.
	Spaces map[string]KeySpace
}

// KeySpace is a space a key reaches: its grant, and the account's role and membership there.
type KeySpace struct {
	Grant        KeyGrant
	Role         string
	MembershipID string
}

// Reaches reports whether the key reaches the space at all. A space it does not reach reads as missing, like one
// that does not exist; an action it lacks in a space it reaches is forbidden.
func (k KeyAccess) Reaches(space string) bool {
	_, ok := k.Spaces[space]
	return ok
}

// Allows reports whether the key may do a with kind in space: the space is granted, the grant lists the action,
// and the account's role there allows content.
func (k KeyAccess) Allows(space string, kind Kind, a KeyAction) bool {
	s, ok := k.Spaces[space]
	return ok && Can(s.Role, ActContent) && s.Grant.Allows(kind, a)
}

// Sees reports whether the key may read a record of kind in space. A record it may not read is missing for it,
// whatever else it may do: it is never told that the record exists.
func (k KeyAccess) Sees(space string, kind Kind) bool {
	return k.Allows(space, kind, KeyRead)
}

// Check is the answer to a key that asks to do a with kind in space: nil when it may; ErrNotFound when it does not
// reach the space; ErrForbidden when it reaches it without that action.
func (k KeyAccess) Check(space string, kind Kind, a KeyAction) error {
	switch {
	case !k.Reaches(space):
		return ErrNotFound
	case !k.Allows(space, kind, a):
		return ErrForbidden
	}
	return nil
}

// ReachedSpace is a space as a key sees it: the space through its account's membership, members included, and
// what the key may do there.
type ReachedSpace struct {
	Space Space
	Grant KeyGrant
}

// NoteQuery is what a key asks of the notes of a space. Every filter left empty matches every note.
type NoteQuery struct {
	SpaceID string
	// Text is looked for in title and body, whatever its case.
	Text string
	// Type is note, list, template or bookmark: a type data does not know counts as note.
	Type      string
	Archived  Opt[bool]
	ProjectID string
	// Limit is 1 to Limits.KeyPage; Offset skips that many notes, newest first.
	Limit, Offset int
}

// TaskQuery is what a key asks of the tasks of a space. Every filter left empty matches every task.
type TaskQuery struct {
	SpaceID string
	// Text is looked for in title and description, whatever its case.
	Text string
	Done Opt[bool]
	// DueFrom and DueTo bound the due day, both included; zero for no bound. A task without a due day is outside
	// any bound.
	DueFrom, DueTo              time.Time
	ProjectID, NoteID, ParentID string
	// Limit is 1 to Limits.KeyPage; Offset skips that many tasks, by due day (those without last), then newest.
	Limit, Offset int
}
