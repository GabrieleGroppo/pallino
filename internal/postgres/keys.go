package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// API keys (httpapi.KeyStore): an account makes them with a session, a program uses them for the account within
// their grants (agent.go). Migration 015.
//
// A key's grants hang on the account's memberships (api_key_grants.membership_id): a space the account leaves, or
// is removed from, or that is deleted, leaves every key of the account at once, and joining again does not bring
// it back.

// keyAccess is who the key whose secret has digest speaks for, and what it may do: ErrUnauthorized for a key that
// does not exist, was revoked or has expired. It reads only the spaces the account is still a member of.
func keyAccess(ctx context.Context, tx *sql.Tx, digest []byte) (cloud.KeyAccess, error) {
	k := cloud.KeyAccess{Spaces: map[string]cloud.KeySpace{}}
	err := tx.QueryRowContext(ctx, `SELECT id::text,user_id::text FROM api_keys WHERE digest=$1 AND (expires_at IS NULL OR expires_at>now())`, digest).Scan(&k.KeyID, &k.UserID)
	if errors.Is(err, sql.ErrNoRows) {
		return k, cloud.ErrUnauthorized
	}
	if err != nil {
		return k, err
	}
	rows, err := tx.QueryContext(ctx, `SELECT m.space_id::text,m.id::text,m.role,g.kind,array_to_string(g.actions,',') FROM api_key_grants g
JOIN space_memberships m ON m.id=g.membership_id WHERE g.key_id=$1 AND m.user_id=$2`, k.KeyID, k.UserID)
	if err != nil {
		return k, err
	}
	defer rows.Close()
	for rows.Next() {
		var space, membership, role, kind, actions string
		if err = rows.Scan(&space, &membership, &role, &kind, &actions); err != nil {
			return k, err
		}
		s, ok := k.Spaces[space]
		if !ok {
			s = cloud.KeySpace{Role: role, MembershipID: membership, Grant: cloud.KeyGrant{SpaceID: space, Actions: map[cloud.Kind][]cloud.KeyAction{}}}
		}
		s.Grant.Actions[cloud.Kind(kind)] = splitActions(actions)
		k.Spaces[space] = s
	}
	return k, rows.Err()
}

func splitActions(s string) []cloud.KeyAction {
	var out []cloud.KeyAction
	for _, a := range strings.Split(s, ",") {
		out = append(out, cloud.KeyAction(a))
	}
	return out
}

// keyWrite is write (tx.go) for a request of an API key: the same boundary, lock, notifications and commit, with
// the key read instead of a session. fn gets a syncState for the writes of sync_*.go: the database's clock read
// once, the limits l, the write in progress.
func (s *Store) keyWrite(ctx context.Context, digest []byte, l cloud.Limits, fn func(tx *sql.Tx, st *syncState, k cloud.KeyAccess) error) error {
	if len(digest) == 0 {
		return cloud.ErrUnauthorized
	}
	var key cloud.KeyAccess
	err := s.writeAs(ctx, func(tx *sql.Tx) (cloud.Principal, error) {
		var err error
		key, err = keyAccess(ctx, tx, digest)
		return cloud.Principal{UserID: key.UserID}, err
	}, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		var now time.Time
		if err := tx.QueryRowContext(ctx, `SELECT clock_timestamp()`).Scan(&now); err != nil {
			return err
		}
		st := &syncState{user: p.UserID, now: now.UTC().Truncate(time.Microsecond), limits: l, w: w, deletingSpaces: map[string]bool{}}
		return fn(tx, st, key)
	})
	s.keyUsed(ctx, key.KeyID)
	return err
}

// keyRead is read (tx.go) for a request of an API key.
func (s *Store) keyRead(ctx context.Context, digest []byte, fn func(tx *sql.Tx, k cloud.KeyAccess) error) error {
	if len(digest) == 0 {
		return cloud.ErrUnauthorized
	}
	var key cloud.KeyAccess
	err := s.readAs(ctx, func(tx *sql.Tx) (cloud.Principal, error) {
		var err error
		key, err = keyAccess(ctx, tx, digest)
		return cloud.Principal{UserID: key.UserID}, err
	}, func(tx *sql.Tx, _ cloud.Principal) error { return fn(tx, key) })
	s.keyUsed(ctx, key.KeyID)
	return err
}

// keyUsed moves last_used_at of a key that answered, at most once a minute, outside the lock and outside the
// request's transaction: it is a hint for its account, not something a request depends on.
func (s *Store) keyUsed(ctx context.Context, id string) {
	if id == "" {
		return
	}
	_, _ = s.DB.ExecContext(ctx, `UPDATE api_keys SET last_used_at=now() WHERE id=$1 AND (last_used_at IS NULL OR last_used_at<now()-interval '1 minute')`, id)
}

// samePassword checks, under the lock, that the account's password is still the one the handler verified: a
// password changed meanwhile refuses, as in DeleteUser.
func samePassword(ctx context.Context, tx *sql.Tx, user, expectedHash string) error {
	var hash string
	err := tx.QueryRowContext(ctx, `SELECT password_hash FROM users WHERE id=$1 FOR UPDATE`, user).Scan(&hash)
	if errors.Is(err, sql.ErrNoRows) || (err == nil && hash != expectedHash) {
		return auth.ErrInvalidCredentials
	}
	return err
}

// CreateAPIKey is a write of the session token: it makes a key whose secret has digest, for the caller, with k's
// name, expiry and grants, and returns it as APIKeys lists it.
//
//  1. The account's password is still passwordHash, the one the handler checked (auth.ErrInvalidCredentials):
//     a key outlives the session that makes it, so the session alone is not enough.
//  2. An expiry that is not after the database's now → InvalidField "expires_at".
//  3. The account has l.AccountKeys keys → ErrTooManyKeys.
//  4. A granted space the caller is not a member of → ErrNotFound, and nothing is kept.
//
// cloud.GrantsFault has been checked by the handler. The write takes no revision and touches nobody: a key is not
// content, and no device is told.
func (s *Store) CreateAPIKey(ctx context.Context, token []byte, passwordHash string, k cloud.APIKey, digest []byte, l cloud.Limits) (cloud.APIKey, error) {
	var out cloud.APIKey
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, _ *writing) error {
		if err := samePassword(ctx, tx, p.UserID, passwordHash); err != nil {
			return err
		}
		if err := futureExpiry(ctx, tx, k.ExpiresAt); err != nil {
			return err
		}
		var count int
		if err := tx.QueryRowContext(ctx, `SELECT count(*) FROM api_keys WHERE user_id=$1`, p.UserID).Scan(&count); err != nil {
			return err
		}
		if count >= l.AccountKeys {
			return cloud.ErrTooManyKeys
		}
		var id string
		if err := tx.QueryRowContext(ctx, `INSERT INTO api_keys(user_id,name,digest,expires_at) VALUES($1,$2,$3,$4) RETURNING id::text`,
			p.UserID, k.Name, digest, nullTime(k.ExpiresAt)).Scan(&id); err != nil {
			return err
		}
		if err := setGrants(ctx, tx, p.UserID, id, k.Grants); err != nil {
			return err
		}
		var err error
		out, err = keyOf(ctx, tx, p.UserID, id)
		return err
	})
	return out, err
}

func futureExpiry(ctx context.Context, tx *sql.Tx, at time.Time) error {
	if at.IsZero() {
		return nil
	}
	var future bool
	if err := tx.QueryRowContext(ctx, `SELECT $1::timestamptz>now()`, at).Scan(&future); err != nil {
		return err
	}
	if !future {
		return cloud.InvalidField{Field: "expires_at"}
	}
	return nil
}

func nullTime(t time.Time) any {
	if t.IsZero() {
		return nil
	}
	return t
}

// setGrants replaces the grants of a key with grants, each on the account's membership of its space: ErrNotFound
// for a space the account is not in.
func setGrants(ctx context.Context, tx *sql.Tx, user, keyID string, grants []cloud.KeyGrant) error {
	if _, err := tx.ExecContext(ctx, `DELETE FROM api_key_grants WHERE key_id=$1`, keyID); err != nil {
		return err
	}
	for _, g := range grants {
		var membership string
		err := tx.QueryRowContext(ctx, `SELECT id::text FROM space_memberships WHERE space_id=$1 AND user_id=$2`, g.SpaceID, user).Scan(&membership)
		if errors.Is(err, sql.ErrNoRows) {
			return cloud.ErrNotFound
		}
		if err != nil {
			return err
		}
		g = g.Canonical()
		for _, kind := range cloud.KeyKinds {
			actions := g.Actions[kind]
			if len(actions) == 0 {
				continue
			}
			names := make([]string, len(actions))
			for i, a := range actions {
				names[i] = string(a)
			}
			if _, err = tx.ExecContext(ctx, `INSERT INTO api_key_grants(key_id,membership_id,kind,actions) VALUES($1,$2,$3,string_to_array($4,','))`,
				keyID, membership, string(kind), strings.Join(names, ",")); err != nil {
				return err
			}
		}
	}
	return nil
}

// APIKeys is a read of the session token: the caller's keys, newest first, without secrets, each with the grants
// of the spaces the account is still in.
func (s *Store) APIKeys(ctx context.Context, token []byte) ([]cloud.APIKey, error) {
	var out []cloud.APIKey
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		var err error
		out, err = keysOf(ctx, tx, p.UserID, "")
		return err
	})
	return out, err
}

// UpdateAPIKey is a write of the session token: a new name when name is not nil, new grants when grants is not
// nil. New grants ask for the password, as a new key does (passwordHash, checked as in CreateAPIKey); a name
// alone does not. A key of another account, or one revoked, is ErrNotFound. It returns the key as it now is.
func (s *Store) UpdateAPIKey(ctx context.Context, token []byte, passwordHash, id string, name *string, grants *[]cloud.KeyGrant) (cloud.APIKey, error) {
	var out cloud.APIKey
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, _ *writing) error {
		var found bool
		if err := tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM api_keys WHERE id=$1 AND user_id=$2)`, id, p.UserID).Scan(&found); err != nil {
			return err
		}
		if !found {
			return cloud.ErrNotFound
		}
		if grants != nil {
			if err := samePassword(ctx, tx, p.UserID, passwordHash); err != nil {
				return err
			}
			if err := setGrants(ctx, tx, p.UserID, id, *grants); err != nil {
				return err
			}
		}
		if name != nil {
			if _, err := tx.ExecContext(ctx, `UPDATE api_keys SET name=$2 WHERE id=$1`, id, *name); err != nil {
				return err
			}
		}
		var err error
		out, err = keyOf(ctx, tx, p.UserID, id)
		return err
	})
	return out, err
}

// RevokeAPIKey is a write of the session token: the key is deleted with its grants, and its next request is 401.
// A key of another account, or unknown, is ErrNotFound.
func (s *Store) RevokeAPIKey(ctx context.Context, token []byte, id string) error {
	return s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, _ *writing) error {
		result, err := tx.ExecContext(ctx, `DELETE FROM api_keys WHERE id=$1 AND user_id=$2`, id, p.UserID)
		if err != nil {
			return err
		}
		if n, err := result.RowsAffected(); err != nil || n == 0 {
			if err == nil {
				err = cloud.ErrNotFound
			}
			return err
		}
		return nil
	})
}

func keyOf(ctx context.Context, tx *sql.Tx, user, id string) (cloud.APIKey, error) {
	list, err := keysOf(ctx, tx, user, id)
	if err == nil && len(list) == 0 {
		err = cloud.ErrNotFound
	}
	if err != nil {
		return cloud.APIKey{}, err
	}
	return list[0], nil
}

// keysOf reads the keys of an account, or only key id when it is not empty, newest first; their grants in the
// order the account joined the spaces.
func keysOf(ctx context.Context, tx *sql.Tx, user, id string) ([]cloud.APIKey, error) {
	rows, err := tx.QueryContext(ctx, `SELECT id::text,name,created_at,expires_at,last_used_at,coalesce(expires_at<=now(),false) FROM api_keys
WHERE user_id=$1 AND ($2='' OR id=nullif($2,'')::uuid) ORDER BY created_at DESC,id DESC`, user, id)
	if err != nil {
		return nil, err
	}
	list := []cloud.APIKey{}
	index := map[string]int{}
	for rows.Next() {
		var k cloud.APIKey
		var expires, used sql.NullTime
		if err = rows.Scan(&k.ID, &k.Name, &k.CreatedAt, &expires, &used, &k.Expired); err != nil {
			rows.Close()
			return nil, err
		}
		k.CreatedAt, k.ExpiresAt, k.LastUsedAt = k.CreatedAt.UTC(), expires.Time.UTC(), used.Time.UTC()
		if !expires.Valid {
			k.ExpiresAt = time.Time{}
		}
		if !used.Valid {
			k.LastUsedAt = time.Time{}
		}
		k.Grants = []cloud.KeyGrant{}
		index[k.ID] = len(list)
		list = append(list, k)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return nil, err
	}
	rows, err = tx.QueryContext(ctx, `SELECT g.key_id::text,m.space_id::text,g.kind,array_to_string(g.actions,',') FROM api_key_grants g
JOIN api_keys k ON k.id=g.key_id JOIN space_memberships m ON m.id=g.membership_id
WHERE k.user_id=$1 AND m.user_id=$1 AND ($2='' OR k.id=nullif($2,'')::uuid) ORDER BY m.created_at,m.id`, user, id)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	for rows.Next() {
		var key, space, kind, actions string
		if err = rows.Scan(&key, &space, &kind, &actions); err != nil {
			return nil, err
		}
		k := &list[index[key]]
		at := -1
		for i, g := range k.Grants {
			if g.SpaceID == space {
				at = i
			}
		}
		if at < 0 {
			k.Grants = append(k.Grants, cloud.KeyGrant{SpaceID: space, Actions: map[cloud.Kind][]cloud.KeyAction{}})
			at = len(k.Grants) - 1
		}
		k.Grants[at].Actions[cloud.Kind(kind)] = splitActions(actions)
	}
	return list, rows.Err()
}
