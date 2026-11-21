package postgres

import (
	"context"
	"database/sql"
	"errors"
	"sort"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/jackc/pgx/v5/pgconn"
)

// All authorization-sensitive writes take this transaction lock. It deliberately
// serializes the small self-hosted installation, including revocation and rotation.
func (s *Store) locked(ctx context.Context) (*sql.Tx, error) {
	tx, err := s.DB.BeginTx(ctx, nil)
	if err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `SELECT pg_advisory_xact_lock(726155902)`); err != nil {
		tx.Rollback()
		return nil, err
	}
	return tx, nil
}

// readOnlyOps neither write nor notify. They read authorization and data from
// one snapshot without the shared lock: a read racing a revocation is
// equivalent to a read served just before it, and SSE checks stay concurrent.
var readOnlyOps = map[string]bool{"account.revision": true, "spaces.list": true, "spaces.get": true}

// Execute runs a command through read or write, which check authorization within the same transaction as the
// command. Writes take the shared lock, so in-flight writes cannot bypass revocation.
func (s *Store) Execute(ctx context.Context, digest []byte, c cloud.Command) (any, error) {
	var result any
	if readOnlyOps[c.Op] {
		err := s.read(ctx, digest, func(tx *sql.Tx, p cloud.Principal) error {
			var err error
			result, err = execute(ctx, tx, p, nil, c)
			return err
		})
		return result, err
	}
	err := s.write(ctx, digest, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		var err error
		if result, err = execute(ctx, tx, p, w, c); err != nil {
			return err
		}
		// The snapshot of spaces.sync carries the caller's head after the merge.
		if v, ok := result.(cloud.SyncResult); ok {
			if err = tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, p.UserID).Scan(&v.Revision); err != nil {
				return err
			}
			result = v
		}
		return nil
	})
	return result, err
}

// Session changes wake local and remote streams so revocation need not wait for a heartbeat.
func (s *Store) commitAndSignal(ctx context.Context, tx *sql.Tx) error {
	if _, err := tx.ExecContext(ctx, `SELECT pg_notify('pallino_changes',current_schema())`); err != nil {
		return err
	}
	if err := tx.Commit(); err != nil {
		return err
	}
	s.signal()
	return nil
}

// write and read are the boundary of every operation that is not a Command (members.go, sync.go, notes.go,
// blobs.go, keys.go). They do for typed methods what Execute does for commands, once, so that no method can forget a step.
// Execute goes through them too.
//
// write runs fn as one write of the caller:
//  1. s.locked: a transaction holding the shared lock, so that writes are ordered and revisions with them;
//  2. principal(token): ErrUnauthorized for a session that is over or revoked, read inside the transaction;
//  3. fn does the work, taking revisions and touching accounts through w (revisions.go);
//  4. a unique violation (SQLSTATE 23505) fn did not expect reads as ErrConflict;
//  5. one pg_notify('pallino_changes', {schema, user, revision}) for each account w touched;
//  6. commit, then signalUser for each of them: SSE streams of this process wake at once, those of other
//     processes through LISTEN (events.go), FCM through the same signal (internal/push).
//
// A write that touched nobody notifies nobody: a retry that changes nothing wakes no device. Nothing slow happens
// under the lock: no hashing of passwords, no file, no network.
func (s *Store) write(ctx context.Context, token []byte, fn func(tx *sql.Tx, p cloud.Principal, w *writing) error) error {
	if len(token) == 0 {
		return cloud.ErrUnauthorized
	}
	return s.writeAs(ctx, func(tx *sql.Tx) (cloud.Principal, error) {
		p, first, err := principal(ctx, tx, token)
		if err == nil && first {
			// The first use of the session's current pair: from now on the refresh token it was made from is spent for
			// good (Refresh).
			err = accessUsed(ctx, tx, token)
		}
		return p, err
	}, fn)
}

// writeAs is write with who the caller is read by who, inside the transaction and under the lock: a session for
// write, an API key for keyWrite (keys.go).
func (s *Store) writeAs(ctx context.Context, who func(tx *sql.Tx) (cloud.Principal, error), fn func(tx *sql.Tx, p cloud.Principal, w *writing) error) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	p, err := who(tx)
	if err != nil {
		return err
	}
	w := &writing{}
	if err = fn(tx, p, w); err != nil {
		var pe *pgconn.PgError
		if errors.As(err, &pe) && pe.Code == "23505" {
			return cloud.ErrConflict
		}
		return err
	}
	users, err := w.notify(ctx, tx)
	if err != nil {
		return err
	}
	if err = tx.Commit(); err != nil {
		return err
	}
	for _, user := range users {
		s.signalUser(user)
	}
	return nil
}

// notify sends one pg_notify for each account the write touched, in the transaction, and returns them for
// signalUser after the commit.
func (w *writing) notify(ctx context.Context, tx *sql.Tx) ([]string, error) {
	users := make([]string, 0, len(w.touched))
	for user := range w.touched {
		users = append(users, user)
	}
	sort.Strings(users)
	for _, user := range users {
		if _, err := tx.ExecContext(ctx, `SELECT pg_notify('pallino_changes',json_build_object('schema',current_schema(),'user',$1::text,'revision',$2::bigint)::text)`, user, w.touched[user]); err != nil {
			return nil, err
		}
	}
	return users, nil
}

// read runs fn as one read of the caller: a read-only REPEATABLE READ transaction without the lock, in which
// authorization and data are one snapshot. A read racing a revocation is a read served just before it.
func (s *Store) read(ctx context.Context, token []byte, fn func(tx *sql.Tx, p cloud.Principal) error) error {
	if len(token) == 0 {
		return cloud.ErrUnauthorized
	}
	first := false
	err := s.readAs(ctx, func(tx *sql.Tx) (cloud.Principal, error) {
		p, f, err := principal(ctx, tx, token)
		first = f
		return p, err
	}, fn)
	// The transaction is read-only, and a second connection held next to it could exhaust the pool: the first use of
	// a pair is recorded once the read is over.
	if err == nil && first {
		return accessUsed(ctx, s.DB, token)
	}
	return err
}

// readAs is read with who the caller is read by who, from the same snapshot as the data.
func (s *Store) readAs(ctx context.Context, who func(tx *sql.Tx) (cloud.Principal, error), fn func(tx *sql.Tx, p cloud.Principal) error) error {
	tx, err := s.DB.BeginTx(ctx, &sql.TxOptions{Isolation: sql.LevelRepeatableRead, ReadOnly: true})
	if err != nil {
		return err
	}
	defer tx.Rollback()
	p, err := who(tx)
	if err != nil {
		return err
	}
	if err = fn(tx, p); err != nil {
		return err
	}
	return tx.Commit()
}
