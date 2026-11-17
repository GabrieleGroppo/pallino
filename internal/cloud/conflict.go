package cloud

import "time"

// Stored is what the server holds for a record, or for the text of a note: the revision of its last change and
// the instant its author gave it. A deleted record is its tombstone (revision and deleted_at). The zero value is a
// record the server never saw.
type Stored struct {
	Revision int64
	At       time.Time
}

// Decide is the one conflict rule of the synchronization. Projects, note headers, note texts, tasks and deletions
// all go through it; nothing else decides who wins.
//
// A write says what it was made from (base, the revision the client last saw) and when it was made (at).
//
//  1. base == current.Revision: the write was made from what the server holds. It is accepted whatever the
//     clocks say (a phone with its clock behind can still edit). A record the server never saw has revision 0, so
//     a creation (base 0) is always accepted.
//  2. Otherwise somebody else wrote in between, and time decides: the write is accepted only if at is strictly
//     after current.At AND not after now. A tie keeps the server's. An instant in the future with a stale base
//     loses: a retry from a clock running ahead must not overwrite what arrived after its first attempt.
//
// stamp is the instant to save when the write is accepted: at, truncated to the microsecond (what PostgreSQL
// keeps) and never after now, so a clock running ahead cannot win every later change.
//
// now is the database's clock_timestamp() read once per request, never the process clock.
//
// The text of a note adds one thing on top of this rule, in the store: a text that is not accepted is kept as a
// version instead of being dropped (docs/API.md, "Versioni").
func Decide(base int64, at time.Time, current Stored, now time.Time) (accept bool, stamp time.Time) {
	now = now.UTC().Truncate(time.Microsecond)
	stamp = at.UTC().Truncate(time.Microsecond)
	if base != current.Revision && (!stamp.After(current.At) || at.After(now)) {
		return false, time.Time{}
	}
	if stamp.After(now) {
		stamp = now
	}
	return true, stamp
}
