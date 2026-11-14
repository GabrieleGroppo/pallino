// Package postgres implements account persistence using explicit SQL and pgx.
package postgres

import (
	"context"
	"database/sql"
	"errors"
	"sync"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/jackc/pgx/v5/pgconn"
	_ "github.com/jackc/pgx/v5/stdlib"
)

type Store struct {
	DB          *sql.DB
	changeMu    sync.Mutex
	changed     chan struct{}
	userChanges map[string]chan struct{}
}

func Open(ctx context.Context, url string) (*Store, error) {
	db, err := sql.Open("pgx", url)
	if err != nil {
		return nil, errors.New("invalid PostgreSQL configuration")
	}
	db.SetMaxOpenConns(10)
	db.SetMaxIdleConns(5)
	db.SetConnMaxLifetime(30 * time.Minute)
	if err := db.PingContext(ctx); err != nil {
		db.Close()
		return nil, errors.New("cannot connect to PostgreSQL")
	}
	return &Store{DB: db}, nil
}

func (s *Store) Ready(ctx context.Context) error {
	rows, err := s.DB.QueryContext(ctx, `SELECT u.username,u.revision,u.sync_epoch,s.version,m.role,a.refresh_expires_at,r.created_at,p.revision FROM users u CROSS JOIN spaces s CROSS JOIN space_memberships m CROSS JOIN auth_sessions a CROSS JOIN refresh_tokens r CROSS JOIN projects p LIMIT 0`)
	if err != nil {
		return err
	}
	return rows.Close()
}

type scanner interface{ Scan(...any) error }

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

func (s *Store) CreateSession(ctx context.Context, id, expectedHash string, digest []byte, expires time.Time) error {
	// Locking the user serializes login against password changes, preventing a
	// login using an old password from issuing a session after revocation.
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	var currentHash string
	if err := tx.QueryRowContext(ctx, `SELECT password_hash FROM users WHERE id=$1 FOR UPDATE`, id).Scan(&currentHash); err != nil {
		return err
	}
	if currentHash != expectedHash {
		return auth.ErrInvalidCredentials
	}
	if _, err := tx.ExecContext(ctx, `INSERT INTO user_sessions(token_hash,user_id,expires_at) VALUES ($1,$2,$3)`, digest, id, expires); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
}

func (s *Store) Authenticate(ctx context.Context, digest []byte) (auth.Account, error) {
	p, err := s.Principal(ctx, digest)
	if err != nil {
		if errors.Is(err, cloud.ErrUnauthorized) {
			err = auth.ErrNotFound
		}
		return auth.Account{}, err
	}
	return scanAccount(s.DB.QueryRowContext(ctx, `SELECT `+accountColumns+` FROM users WHERE id=$1`, p.UserID))
}
func (s *Store) DeleteSession(ctx context.Context, digest []byte) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	if _, err = tx.ExecContext(ctx, `DELETE FROM auth_sessions WHERE access_hash=$1`, digest); err != nil {
		return err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM user_sessions WHERE token_hash=$1`, digest); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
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
	if _, err := tx.ExecContext(ctx, `DELETE FROM user_sessions WHERE user_id=$1`, id); err != nil {
		return err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM auth_sessions WHERE user_id=$1`, id); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
}

// DeleteUser deletes an account and, by cascade, everything that belongs to
// it. expectedHash guards against a password changed meanwhile, like
// ChangePassword. Open SSE streams close at their next check.
func (s *Store) DeleteUser(ctx context.Context, id, expectedHash string) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	result, err := tx.ExecContext(ctx, `DELETE FROM users WHERE id=$1 AND password_hash=$2`, id, expectedHash)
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
	if _, err = tx.ExecContext(ctx, `SELECT pg_notify('pallino_changes',current_schema())`); err != nil {
		return err
	}
	return s.commitAndSignal(ctx, tx)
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

func (s *Store) PruneSessions(ctx context.Context) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	// Consumed refresh tokens older than the renewal window no longer prove
	// replay; reusing one then fails as unknown without revoking the session.
	// Sync tombstones are retained until a reset protocol is introduced.
	for _, query := range []string{`DELETE FROM user_sessions WHERE expires_at<=now()`, `DELETE FROM auth_sessions WHERE refresh_expires_at<=now()`, `DELETE FROM refresh_tokens WHERE consumed AND created_at<now()-interval '90 days'`} {
		if _, err = tx.ExecContext(ctx, query); err != nil {
			return err
		}
	}
	return s.commitAndSignal(ctx, tx)
}

func (s *Store) UpdateProfileUsername(ctx context.Context, id, first, last, username string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `UPDATE users SET first_name=$1,last_name=$2,username=coalesce(nullif($3,''),username),updated_at=now() WHERE id=$4 RETURNING `+accountColumns, first, last, username, id))
	var pe *pgconn.PgError
	if errors.As(err, &pe) && pe.Code == "23505" {
		return a.User, auth.ErrUsernameExists
	}
	return a.User, err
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
