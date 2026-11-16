package postgres

import (
	"context"
	"database/sql"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The pull: what changed for an account since its cursor (docs/API.md, "Il giro di pull"). Phase 1 for spaces
// and projects, then one stage per kind.
//
// What an account sees. A record is visible to an account when the account is a member of the record's space;
// nothing else gives access, and the creator of a record has no more right to it than any member.
//
// What is new for an account. A record's revision AS THE CALLER SEES IT is the greater of the row's revision and
// the revision of the caller's membership in the row's space:
//
//	seen = GREATEST(row.revision, membership.revision)
//
// so whoever enters a space receives all of it at the next round, without any row being rewritten, and whoever
// was already in it receives only what changed. A note's text travels when
// GREATEST(note.text_revision, membership.revision) > since.
//
// The round. One request can't carry everything, and a client must receive what a record refers to before the
// record. So a round is ordered by stage (cloud.Stages), then by (seen, key):
//
//   - the first request of a round (no page) fixes `until`, the caller's head after the writes of that request;
//   - every page holds the CURRENT state of the rows with seen > since, rows past `until` included: nothing is
//     held back, so a row changed during the round is at most delivered twice, never skipped;
//   - a page ends at Limits.PageRecords records or Limits.PageBytes of note text and data, and always holds at
//     least one record;
//   - `more` is true while a stage has rows left or a later stage has any; `page` then says where to go on;
//   - the cursor to save is `since` while `more`, and `until` when the round is over.
//
// Deletions come last and are the tombstones with revision > since (the membership's revision does not count: who
// has just entered has nothing to delete) of the spaces the caller is in, plus the legacy ones of the caller
// (space_id NULL, from before 009). Two are left out: every tombstone when since is 0, and the tombstone of a
// record the caller can see alive in another of their spaces (it moved, it was not deleted).

// pullPage reads one page. since and page come from the request; head is the caller's users.revision after the
// writes. It fills Until, NextSince, More, Page, Projects, Notes, Tasks and Deleted of the delta.
func pullPage(ctx context.Context, tx *sql.Tx, user string, since int64, page cloud.Page, first bool, head int64, l cloud.Limits, out *cloud.SyncDelta) error {
	return cloud.ErrNotImplemented
}

// spacesSnapshot reads the caller's spaces for the answer: the spaces it is in, each with the caller's role and
// membership, the owner's username and the members (membersOf), and the caller's space tombstones with their
// reason. It is whole in every answer, not paged and not filtered by since: a client compares it with what it has.
func spacesSnapshot(ctx context.Context, tx *sql.Tx, user string) (cloud.SyncResult, error) {
	return cloud.SyncResult{}, cloud.ErrNotImplemented
}
