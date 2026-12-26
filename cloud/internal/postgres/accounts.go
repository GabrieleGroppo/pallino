package postgres

import (
	"context"
	"database/sql"
	"errors"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
	"github.com/jackc/pgx/v5/pgconn"
)

func scanAccount(row scanner) (auth.Account, error) {
	var a auth.Account
	err := row.Scan(&a.ID, &a.Email, &a.FirstName, &a.LastName, &a.CreatedAt, &a.UpdatedAt, &a.PasswordHash, &a.Username)
	if errors.Is(err, sql.ErrNoRows) {
		return a, auth.ErrNotFound
	}
	return a, err
}

const accountColumns = `id::text, email, first_name, last_name, created_at, updated_at, password_hash, username`

func (s *Store) CreateUser(ctx context.Context, email, first, last, hash string) (auth.User, error) {
	return s.CreateUserWithUsername(ctx, email, first, last, hash, "")
}
func (s *Store) CreateUserWithUsername(ctx context.Context, email, first, last, hash, username string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `INSERT INTO users(email, first_name, last_name, password_hash,username)
        VALUES ($1,$2,$3,$4,coalesce(nullif($5,''),'u_'||replace(gen_random_uuid()::text,'-',''))) RETURNING `+accountColumns, email, first, last, hash, username))
	var pgerr *pgconn.PgError
	if errors.As(err, &pgerr) && pgerr.Code == "23505" && pgerr.ConstraintName == "users_username_key" {
		return a.User, auth.ErrUsernameExists
	}
	if errors.As(err, &pgerr) && pgerr.Code == "23505" && pgerr.ConstraintName == "users_email_key" {
		return a.User, auth.ErrEmailExists
	}
	return a.User, err
}

func (s *Store) AccountByEmail(ctx context.Context, email string) (auth.Account, error) {
	return scanAccount(s.DB.QueryRowContext(ctx, `SELECT `+accountColumns+` FROM users WHERE email=$1 OR username=$1`, email))
}

func (s *Store) UpdateProfile(ctx context.Context, id, first, last string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `UPDATE users SET first_name=$2,last_name=$3,updated_at=now() WHERE id=$1 RETURNING `+accountColumns, id, first, last))
	return a.User, err
}

func (s *Store) ChangePassword(ctx context.Context, id, oldHash, newHash string) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	result, err := tx.ExecContext(ctx, `UPDATE users SET password_hash=$3,updated_at=now() WHERE id=$1 AND password_hash=$2`, id, oldHash, newHash)
	if err != nil {
		return err
	}
	n, err := result.RowsAffected()
	if err != nil {
		return err
	}
	if n != 1 {
		return auth.ErrInvalidCredentials
	}
	if err = endAccess(ctx, tx, id); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
}

// endAccess ends what the earlier password opened, once it has changed: every session, and the links for a new one.
func endAccess(ctx context.Context, tx *sql.Tx, id string) error {
	for _, query := range []string{`DELETE FROM user_sessions WHERE user_id=$1`, `DELETE FROM auth_sessions WHERE user_id=$1`, `DELETE FROM password_resets WHERE user_id=$1`} {
		if _, err := tx.ExecContext(ctx, query, id); err != nil {
			return err
		}
	}
	return nil
}

// CreatePasswordReset keeps the digest of a new link's secret for the account with that email or username, valid for
// auth.ResetLife. auth.ErrNotFound without such an account, auth.ErrTooManyResets at auth.ResetLinks that still work:
// the earlier ones stay, so that asking for someone else does not undo the link they are about to open.
func (s *Store) CreatePasswordReset(ctx context.Context, login string, digest []byte) (auth.User, error) {
	tx, err := s.locked(ctx)
	if err != nil {
		return auth.User{}, err
	}
	defer tx.Rollback()
	a, err := scanAccount(tx.QueryRowContext(ctx, `SELECT `+accountColumns+` FROM users WHERE email=$1 OR username=$1`, login))
	if err != nil {
		return auth.User{}, err
	}
	var links int
	if err = tx.QueryRowContext(ctx, `SELECT count(*) FROM password_resets WHERE user_id=$1 AND expires_at>now()`, a.ID).Scan(&links); err != nil {
		return auth.User{}, err
	}
	if links >= auth.ResetLinks {
		return auth.User{}, auth.ErrTooManyResets
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO password_resets(digest,user_id,expires_at) VALUES($1,$2,now()+make_interval(secs=>$3))`, digest, a.ID, auth.ResetLife.Seconds()); err != nil {
		return auth.User{}, err
	}
	return a.User, tx.Commit()
}

// ResetPassword changes the password of the account a link was sent to, and ends its sessions and its links, this
// one included. cloud.ErrGone for a link nobody was sent, used, past its end, or from before another change.
func (s *Store) ResetPassword(ctx context.Context, digest []byte, newHash string) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	var id string
	err = tx.QueryRowContext(ctx, `UPDATE users SET password_hash=$2,updated_at=now() WHERE id=(SELECT user_id FROM password_resets WHERE digest=$1 AND expires_at>now()) RETURNING id::text`, digest, newHash).Scan(&id)
	if errors.Is(err, sql.ErrNoRows) {
		return cloud.ErrGone
	}
	if err != nil {
		return err
	}
	if err = endAccess(ctx, tx, id); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
}

// DeleteUser deletes an account and, by cascade, everything that belongs to
// it. expectedHash guards against a password changed meanwhile, like
// ChangePassword. The spaces it owns end for every member, and it leaves the
// others (leaveAll). Open SSE streams close at their next check.
func (s *Store) DeleteUser(ctx context.Context, id, expectedHash string) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	var hash string
	err = tx.QueryRowContext(ctx, `SELECT password_hash FROM users WHERE id=$1 FOR UPDATE`, id).Scan(&hash)
	if errors.Is(err, sql.ErrNoRows) || (err == nil && hash != expectedHash) {
		return auth.ErrInvalidCredentials
	}
	if err != nil {
		return err
	}
	// The cascade writes no tombstone and wakes nobody: who shares a space with the account is told first.
	w := &writing{}
	if err = leaveAll(ctx, tx, w, id); err != nil {
		return err
	}
	delete(w.touched, id)
	if _, err = tx.ExecContext(ctx, `DELETE FROM users WHERE id=$1`, id); err != nil {
		return err
	}
	users, err := w.notify(ctx, tx)
	if err != nil {
		return err
	}
	if err = s.commitAndSignal(ctx, tx); err != nil {
		return err
	}
	for _, user := range users {
		s.signalUser(user)
	}
	return nil
}

// RotateEpochs gives every account a new sync epoch: its clients start again from zero at their next round, keeping
// their data. For the operator, after restoring the database from a backup.
func (s *Store) RotateEpochs(ctx context.Context) (int64, error) {
	tx, err := s.locked(ctx)
	if err != nil {
		return 0, err
	}
	defer tx.Rollback()
	result, err := tx.ExecContext(ctx, `UPDATE users SET sync_epoch=gen_random_uuid()`)
	if err != nil {
		return 0, err
	}
	n, err := result.RowsAffected()
	if err != nil {
		return 0, err
	}
	return n, s.commitAndSignal(ctx, tx)
}

func (s *Store) UpdateProfileUsername(ctx context.Context, id, first, last, username string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `UPDATE users SET first_name=$1,last_name=$2,username=coalesce(nullif($3,''),username),updated_at=now() WHERE id=$4 RETURNING `+accountColumns, first, last, username, id))
	var pe *pgconn.PgError
	if errors.As(err, &pe) && pe.Code == "23505" {
		return a.User, auth.ErrUsernameExists
	}
	return a.User, err
}
