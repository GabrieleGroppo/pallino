package postgres

import (
	"context"
	"database/sql"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// nextRevision is the counter of today: one per account, kept in users.revision. Phase 1 replaces it with
// writing.next, and deletes it.
func nextRevision(ctx context.Context, tx *sql.Tx, user string) (int64, error) {
	var n int64
	err := tx.QueryRowContext(ctx, `UPDATE users SET revision=revision+1 WHERE id=$1 RETURNING revision`, user).Scan(&n)
	return n, err
}

// Revisions from phase 1 (migration 009).
//
// One counter for the whole server (table sync_counter), not one per account: a row has one revision, and in a
// shared space several accounts read it, each with its own cursor. Every write takes its revisions from this
// counter, under the shared lock, so they grow in the order of the commits.
//
// users.revision stays, with another meaning: the last revision that concerns the account, its head. It is what
// POST /v1/sync answers as `revision`, what a cursor can't be past, and what SSE and FCM carry. A change in a
// space moves the head of every member of the space to the revision of the change: that is "touching".
//
// Rows changed by the same transaction may share one revision or take one each: nothing may rely on either. What
// a client relies on is that a row's revision only grows, and that its cursor never skips a row (pull.go orders
// by revision and then by ID).

// writing is one write in progress: the revisions it took and the accounts it touched, for Store.write to
// notify after the commit.
type writing struct {
	// touched: account ID to its new head.
	touched map[string]int64
}

// next takes the next revision of the server.
func (w *writing) next(ctx context.Context, tx *sql.Tx) (int64, error) {
	return 0, cloud.ErrNotImplemented
}

// touchSpace moves the head of every member of the space to revision.
func (w *writing) touchSpace(ctx context.Context, tx *sql.Tx, spaceID string, revision int64) error {
	return cloud.ErrNotImplemented
}

// touchUser moves the head of one account to revision: for who has just left a space, or was removed from it, and
// is no longer reached by touchSpace.
func (w *writing) touchUser(ctx context.Context, tx *sql.Tx, userID string, revision int64) error {
	return cloud.ErrNotImplemented
}
