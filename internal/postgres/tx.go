package postgres

import (
	"context"
	"database/sql"
	"errors"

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

// Execute checks authorization within the same transaction as the command.
// Writes take the shared lock, so in-flight writes cannot bypass revocation.
func (s *Store) Execute(ctx context.Context, digest []byte, c cloud.Command) (any, error) {
	if len(digest) == 0 {
		return nil, cloud.ErrUnauthorized
	}
	var tx *sql.Tx
	var err error
	if readOnlyOps[c.Op] {
		tx, err = s.DB.BeginTx(ctx, &sql.TxOptions{Isolation: sql.LevelRepeatableRead, ReadOnly: true})
	} else {
		tx, err = s.locked(ctx)
	}
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()
	p, err := principal(ctx, tx, digest)
	if err != nil {
		return nil, err
	}
	result, wrote, err := execute(ctx, tx, p, c)
	if err != nil {
		var pe *pgconn.PgError
		if errors.As(err, &pe) && pe.Code == "23505" {
			return nil, cloud.ErrConflict
		}
		return nil, err
	}
	var revision int64
	if wrote && c.Op != "sync" {
		if err = tx.QueryRowContext(ctx, `UPDATE users SET revision=revision+1 WHERE id=$1 RETURNING revision`, p.UserID).Scan(&revision); err != nil {
			return nil, err
		}
	} else if err = tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, p.UserID).Scan(&revision); err != nil {
		return nil, err
	}
	if v, ok := result.(cloud.SyncResult); ok {
		v.Revision = revision
		result = v
	}
	// A synchronization that changed nothing wakes no other device.
	if wrote {
		if _, err = tx.ExecContext(ctx, `SELECT pg_notify('pallino_changes',json_build_object('schema',current_schema(),'user', $1::text,'revision',$2::bigint)::text)`, p.UserID, revision); err != nil {
			return nil, err
		}
	}
	if err = tx.Commit(); err != nil {
		return nil, err
	}
	if wrote {
		s.signalUser(p.UserID)
	}
	return result, nil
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
// blobs.go). They do for typed methods what Execute does for commands, once, so that no method can forget a step.
// Phase 1 writes them and makes Execute use them too.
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
	return cloud.ErrNotImplemented
}

// read runs fn as one read of the caller: a read-only REPEATABLE READ transaction without the lock, in which
// authorization and data are one snapshot. A read racing a revocation is a read served just before it.
func (s *Store) read(ctx context.Context, token []byte, fn func(tx *sql.Tx, p cloud.Principal) error) error {
	return cloud.ErrNotImplemented
}
