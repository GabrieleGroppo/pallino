package postgres

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

type queryer interface {
	QueryRowContext(context.Context, string, ...any) *sql.Row
}

type execer interface {
	ExecContext(context.Context, string, ...any) (sql.Result, error)
}

// principal is who the access token speaks for. first is true the first time the access token of a pair is
// presented: the caller then records it with accessUsed, outside a read-only transaction.
func principal(ctx context.Context, q queryer, digest []byte) (p cloud.Principal, first bool, err error) {
	err = q.QueryRowContext(ctx, `SELECT id::text,user_id::text,expires_at,NOT access_used FROM auth_sessions WHERE access_hash=$1 AND expires_at>now() AND refresh_expires_at>now()`, digest).Scan(&p.SessionID, &p.UserID, &p.Expires, &first)
	if errors.Is(err, sql.ErrNoRows) {
		err = q.QueryRowContext(ctx, `SELECT user_id::text,expires_at FROM user_sessions WHERE token_hash=$1 AND expires_at>now()`, digest).Scan(&p.UserID, &p.Expires)
	}
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrUnauthorized
	}
	return p, first, err
}

// accessUsed records that the access token of the session's current pair has reached its holder. From then on the
// refresh token the pair was made from, presented again, is a token used twice and not a retry (Refresh). It writes
// once per pair.
func accessUsed(ctx context.Context, e execer, digest []byte) error {
	_, err := e.ExecContext(ctx, `UPDATE auth_sessions SET access_used=true WHERE access_hash=$1 AND NOT access_used`, digest)
	return err
}

func (s *Store) Principal(ctx context.Context, digest []byte) (cloud.Principal, error) {
	p, first, err := principal(ctx, s.DB, digest)
	if err == nil && first {
		err = accessUsed(ctx, s.DB, digest)
	}
	return p, err
}
func issue(ctx context.Context, tx *sql.Tx, userID string) (cloud.Tokens, error) {
	access, ad := auth.NewToken()
	refresh, rd := auth.NewToken()
	t := cloud.Tokens{AccessToken: access, RefreshToken: refresh, TokenType: "Bearer", ExpiresAt: time.Now().UTC().Add(15 * time.Minute), RefreshExpiresAt: time.Now().UTC().Add(90 * 24 * time.Hour)}
	var id string
	err := tx.QueryRowContext(ctx, `INSERT INTO auth_sessions(user_id,access_hash,expires_at,refresh_expires_at) VALUES($1,$2,$3,$4) RETURNING id`, userID, ad, t.ExpiresAt, t.RefreshExpiresAt).Scan(&id)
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
	t, err := issue(ctx, tx, userID)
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
	var consumed, used bool
	var expiry time.Time
	// FOR UPDATE: accessUsed, which runs outside the lock, waits for this rotation and then finds the old pair gone.
	err = tx.QueryRowContext(ctx, `SELECT s.id::text,r.consumed,s.refresh_expires_at,s.access_used FROM refresh_tokens r JOIN auth_sessions s ON s.id=r.session_id WHERE r.digest=$1 FOR UPDATE OF s`, digest).Scan(&id, &consumed, &expiry, &used)
	if errors.Is(err, sql.ErrNoRows) {
		return cloud.Tokens{}, cloud.ErrUnauthorized
	}
	if err != nil {
		return cloud.Tokens{}, err
	}
	retry := false
	if consumed && !used && time.Now().Before(expiry) {
		// A spent token is a retry when it is the one the current pair was made from and nobody has used that pair:
		// the answer to the refresh never reached the client (a timeout while the server wakes up, a connection cut,
		// the app closed mid-request). Only that client can hold the token, so the unused pair is withdrawn, its
		// refresh token counts as spent, and a new pair takes its place.
		res, err := tx.ExecContext(ctx, `UPDATE refresh_tokens SET consumed=true WHERE session_id=$1 AND previous=$2 AND NOT consumed`, id, digest)
		if err != nil {
			return cloud.Tokens{}, err
		}
		n, err := res.RowsAffected()
		if err != nil {
			return cloud.Tokens{}, err
		}
		retry = n > 0
	}
	if (consumed && !retry) || !time.Now().Before(expiry) {
		// A token used twice: whoever else holds the session loses it too.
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
	if _, err = tx.ExecContext(ctx, `INSERT INTO refresh_tokens(digest,session_id,previous) VALUES($1,$2,$3)`, rd, id, digest); err != nil {
		return t, err
	}
	if _, err = tx.ExecContext(ctx, `UPDATE auth_sessions SET access_hash=$1,expires_at=$2,refresh_expires_at=$3,access_used=false WHERE id=$4`, ad, t.ExpiresAt, t.RefreshExpiresAt, id); err != nil {
		return t, err
	}
	return t, tx.Commit()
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

func (s *Store) PruneSessions(ctx context.Context) error {
	tx, err := s.locked(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	// Consumed refresh tokens older than the renewal window no longer prove
	// replay; reusing one then fails as unknown without revoking the session.
	// Sync tombstones are retained until a reset protocol is introduced.
	for _, query := range []string{`DELETE FROM user_sessions WHERE expires_at<=now()`, `DELETE FROM auth_sessions WHERE refresh_expires_at<=now()`, `DELETE FROM refresh_tokens WHERE consumed AND created_at<now()-interval '90 days'`, `DELETE FROM password_resets WHERE expires_at<=now()`} {
		if _, err = tx.ExecContext(ctx, query); err != nil {
			return err
		}
	}
	return s.commitAndSignal(ctx, tx)
}
