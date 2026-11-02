// Package postgres implements account persistence using explicit SQL and pgx.
package postgres

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/jackc/pgx/v5/pgconn"
	_ "github.com/jackc/pgx/v5/stdlib"
)

type Store struct{ DB *sql.DB }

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
	rows, err := s.DB.QueryContext(ctx, `SELECT id FROM users LIMIT 0`)
	if err != nil {
		return err
	}
	return rows.Close()
}

type scanner interface{ Scan(...any) error }

func scanAccount(row scanner) (auth.Account, error) {
	var a auth.Account
	err := row.Scan(&a.ID, &a.Email, &a.FirstName, &a.LastName, &a.CreatedAt, &a.UpdatedAt, &a.PasswordHash)
	if errors.Is(err, sql.ErrNoRows) {
		return a, auth.ErrNotFound
	}
	return a, err
}

const accountColumns = `id::text, email, first_name, last_name, created_at, updated_at, password_hash`

func (s *Store) CreateUser(ctx context.Context, email, first, last, hash string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `INSERT INTO users(email, first_name, last_name, password_hash)
        VALUES ($1,$2,$3,$4) RETURNING `+accountColumns, email, first, last, hash))
	var pgerr *pgconn.PgError
	if errors.As(err, &pgerr) && pgerr.Code == "23505" && pgerr.ConstraintName == "users_email_key" {
		return a.User, auth.ErrEmailExists
	}
	return a.User, err
}

func (s *Store) AccountByEmail(ctx context.Context, email string) (auth.Account, error) {
	return scanAccount(s.DB.QueryRowContext(ctx, `SELECT `+accountColumns+` FROM users WHERE email=$1`, email))
}

func (s *Store) CreateSession(ctx context.Context, id, expectedHash string, digest []byte, expires time.Time) error {
	// Locking the user serializes login against password changes, preventing a
	// login using an old password from issuing a session after revocation.
	tx, err := s.DB.BeginTx(ctx, nil)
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
	return tx.Commit()
}

func (s *Store) Authenticate(ctx context.Context, digest []byte) (auth.Account, error) {
	return scanAccount(s.DB.QueryRowContext(ctx, `SELECT u.id::text,u.email,u.first_name,u.last_name,u.created_at,u.updated_at,u.password_hash
        FROM users u JOIN user_sessions s ON s.user_id=u.id WHERE s.token_hash=$1 AND s.expires_at>now()`, digest))
}

func (s *Store) DeleteSession(ctx context.Context, digest []byte) error {
	_, err := s.DB.ExecContext(ctx, `DELETE FROM user_sessions WHERE token_hash=$1`, digest)
	return err
}

func (s *Store) UpdateProfile(ctx context.Context, id, first, last string) (auth.User, error) {
	a, err := scanAccount(s.DB.QueryRowContext(ctx, `UPDATE users SET first_name=$2,last_name=$3,updated_at=now() WHERE id=$1 RETURNING `+accountColumns, id, first, last))
	return a.User, err
}

func (s *Store) ChangePassword(ctx context.Context, id, oldHash, newHash string) error {
	tx, err := s.DB.BeginTx(ctx, nil)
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
	return tx.Commit()
}

func (s *Store) PruneSessions(ctx context.Context) error {
	_, err := s.DB.ExecContext(ctx, `DELETE FROM user_sessions WHERE expires_at<=now()`)
	return err
}
