package cloud

import (
	"regexp"
	"time"
)

// Project revisions are server cursors; timestamps decide only concurrent edits.
type ProjectState struct {
	ID, SpaceID, Name string
	// Icon is the key of the project's icon, "" for none; nil when the write does not say, as earlier clients
	// don't: the project keeps the icon it has.
	Icon         *string
	UpdatedAt    time.Time
	BaseRevision int64
}

// Project is a project as the server holds it. It is typed, unlike notes and tasks: the server joins projects by
// name, so it has to read the name.
type Project struct {
	ID, SpaceID, Name string
	// Icon is nil while no client that knows icons has written the project: a client keeps the icon it has.
	Icon      *string
	UpdatedAt time.Time
	Revision  int64
}

// iconKey is what an icon's key looks like: a lowercase word of at most 32 characters, as the app names its icons
// ("school", "travel"). The server doesn't know which icons there are: an app newer than it may have more.
var iconKey = regexp.MustCompile(`^[a-z][a-z0-9_-]{0,31}$`)

// ValidIcon reports whether icon can be a project's: "" (none) or a key. Migration 016 checks the same.
func ValidIcon(icon string) bool {
	return icon == "" || iconKey.MatchString(icon)
}

// SameIcon reports whether two icons are the same, nil (not known) being only the same as nil.
func SameIcon(a, b *string) bool {
	if a == nil || b == nil {
		return a == b
	}
	return *a == *b
}
