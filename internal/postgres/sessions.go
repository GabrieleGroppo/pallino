package postgres

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// All authorization-sensitive writes take this transaction lock. It deliberately
// serializes the small self-hosted installation, including revocation and claim.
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

type queryer interface {
	QueryRowContext(context.Context, string, ...any) *sql.Row
}

func principal(ctx context.Context, q queryer, digest []byte) (cloud.Principal, error) {
	var p cloud.Principal
	err := q.QueryRowContext(ctx, `SELECT id::text,coalesce(user_id::text,''),coalesce(membership_id::text,''),expires_at FROM auth_sessions WHERE access_hash=$1 AND expires_at>now() AND refresh_expires_at>now()`, digest).Scan(&p.SessionID, &p.UserID, &p.MembershipID, &p.Expires)
	if errors.Is(err, sql.ErrNoRows) {
		err = q.QueryRowContext(ctx, `SELECT user_id::text,expires_at FROM user_sessions WHERE token_hash=$1 AND expires_at>now()`, digest).Scan(&p.UserID, &p.Expires)
	}
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrUnauthorized
	}
	return p, err
}
func (s *Store) Principal(ctx context.Context, digest []byte) (cloud.Principal, error) {
	return principal(ctx, s.DB, digest)
}
func issue(ctx context.Context, tx *sql.Tx, userID, memberID string) (cloud.Tokens, error) {
	access, ad := auth.NewToken()
	refresh, rd := auth.NewToken()
	t := cloud.Tokens{AccessToken: access, RefreshToken: refresh, TokenType: "Bearer", ExpiresAt: time.Now().UTC().Add(15 * time.Minute), RefreshExpiresAt: time.Now().UTC().Add(90 * 24 * time.Hour)}
	var id string
	err := tx.QueryRowContext(ctx, `INSERT INTO auth_sessions(user_id,membership_id,access_hash,expires_at,refresh_expires_at) VALUES(nullif($1,'')::uuid,nullif($2,'')::uuid,$3,$4,$5) RETURNING id`, userID, memberID, ad, t.ExpiresAt, t.RefreshExpiresAt).Scan(&id)
	if err == nil {
		_, err = tx.ExecContext(ctx, `INSERT INTO refresh_tokens(digest,session_id) VALUES($1,$2)`, rd, id)
	}
	return t, err
}
func (s *Store) IssueSession(ctx context.Context, userID, expectedHash string) (cloud.Tokens, error) {
	tx, err := s.locked(ctx)
	if err != nil {
		return cloud.Tokens{}, err
	}
	defer tx.Rollback()
	var hash string
	if err = tx.QueryRowContext(ctx, `SELECT password_hash FROM users WHERE id=$1 FOR UPDATE`, userID).Scan(&hash); err != nil {
		return cloud.Tokens{}, err
	}
	if hash != expectedHash {
		return cloud.Tokens{}, auth.ErrInvalidCredentials
	}
	t, err := issue(ctx, tx, userID, "")
	if err != nil {
		return t, err
	}
	return t, tx.Commit()
}
func (s *Store) Refresh(ctx context.Context, digest []byte) (cloud.Tokens, error) {
	tx, err := s.locked(ctx)
	if err != nil {
		return cloud.Tokens{}, err
	}
	defer tx.Rollback()
	var id string
	var consumed bool
	var expiry time.Time
	err = tx.QueryRowContext(ctx, `SELECT s.id::text,r.consumed,s.refresh_expires_at FROM refresh_tokens r JOIN auth_sessions s ON s.id=r.session_id WHERE r.digest=$1`, digest).Scan(&id, &consumed, &expiry)
	if errors.Is(err, sql.ErrNoRows) {
		return cloud.Tokens{}, cloud.ErrUnauthorized
	}
	if err != nil {
		return cloud.Tokens{}, err
	}
	if consumed || !time.Now().Before(expiry) {
		if _, err = tx.ExecContext(ctx, `DELETE FROM auth_sessions WHERE id=$1`, id); err != nil {
			return cloud.Tokens{}, err
		}
		if err = tx.Commit(); err != nil {
			return cloud.Tokens{}, err
		}
		return cloud.Tokens{}, cloud.ErrUnauthorized
	}
	access, ad := auth.NewToken()
	refresh, rd := auth.NewToken()
	t := cloud.Tokens{AccessToken: access, RefreshToken: refresh, TokenType: "Bearer", ExpiresAt: time.Now().UTC().Add(15 * time.Minute), RefreshExpiresAt: time.Now().UTC().Add(90 * 24 * time.Hour)}
	if _, err = tx.ExecContext(ctx, `UPDATE refresh_tokens SET consumed=true WHERE digest=$1`, digest); err != nil {
		return t, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO refresh_tokens(digest,session_id) VALUES($1,$2)`, rd, id); err != nil {
		return t, err
	}
	if _, err = tx.ExecContext(ctx, `UPDATE auth_sessions SET access_hash=$1,expires_at=$2,refresh_expires_at=$3 WHERE id=$4`, ad, t.ExpiresAt, t.RefreshExpiresAt, id); err != nil {
		return t, err
	}
	return t, tx.Commit()
}
