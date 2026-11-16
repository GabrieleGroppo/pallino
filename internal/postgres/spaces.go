package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

func validName(s string) bool {
	return utf8.ValidString(s) && len(strings.TrimSpace(s)) > 0 && utf8.RuneCountInString(s) <= 100 && !strings.ContainsAny(s, "\x00\r\n")
}
func validSpace(c cloud.Command) bool {
	return validFields(c.Name, c.Palette, c.Prompt)
}
func validFields(name string, palette int, prompt string) bool {
	return validName(name) && palette >= 0 && palette <= 7 && utf8.ValidString(prompt) && utf8.RuneCountInString(prompt) <= 10000 && !strings.ContainsRune(prompt, 0)
}

// Access to a space always goes through a membership. Today the creator's
// owner membership is the only one; future sharing only adds member rows.
func membership(ctx context.Context, tx *sql.Tx, userID, spaceID string) (string, error) {
	var role string
	err := tx.QueryRowContext(ctx, `SELECT role FROM space_memberships WHERE space_id=$1 AND user_id=$2`, spaceID, userID).Scan(&role)
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrNotFound
	}
	return role, err
}
func spaceList(ctx context.Context, tx *sql.Tx, userID, id string) ([]cloud.Space, error) {
	rows, err := tx.QueryContext(ctx, `SELECT s.id::text,s.name,s.palette,s.prompt,s.version,m.role,m.id::text,s.updated_at FROM spaces s JOIN space_memberships m ON m.space_id=s.id WHERE m.user_id=$1 AND ($2='' OR s.id=nullif($2,'')::uuid) ORDER BY s.id`, userID, id)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []cloud.Space{}
	for rows.Next() {
		var v cloud.Space
		if err = rows.Scan(&v.ID, &v.Name, &v.Palette, &v.Prompt, &v.Version, &v.Role, &v.MembershipID, &v.UpdatedAt); err != nil {
			return nil, err
		}
		v.UpdatedAt = v.UpdatedAt.UTC()
		result = append(result, v)
	}
	return result, rows.Err()
}

// insertSpace creates a space with its owner membership. A nil updatedAt is
// the database's now().
func insertSpace(ctx context.Context, tx *sql.Tx, userID, id, name string, palette int, prompt string, updatedAt *time.Time) error {
	if _, err := tx.ExecContext(ctx, `INSERT INTO spaces(id,owner_id,name,palette,prompt,updated_at) VALUES($1,$2,$3,$4,$5,coalesce($6::timestamptz,now()))`, id, userID, strings.TrimSpace(name), palette, prompt, updatedAt); err != nil {
		return err
	}
	_, err := tx.ExecContext(ctx, `INSERT INTO space_memberships(space_id,user_id,name,role) SELECT $1,id,username,'owner' FROM users WHERE id=$2`, id, userID)
	return err
}

// deleteSpace removes a space and leaves its tombstone, keeping the latest
// deletion time. A nil deletedAt is the database's now().
func deleteSpace(ctx context.Context, tx *sql.Tx, id string, deletedAt *time.Time) error {
	// Record every cascaded content deletion before its live row disappears.
	rows, err := tx.QueryContext(ctx, `SELECT id::text,owner_id::text FROM projects WHERE space_id=$1 ORDER BY id`, id)
	if err != nil {
		return err
	}
	type child struct{ id, owner string }
	var children []child
	for rows.Next() {
		var c child
		if err = rows.Scan(&c.id, &c.owner); err != nil {
			rows.Close()
			return err
		}
		children = append(children, c)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return err
	}
	for _, c := range children {
		var rev int64
		if err = tx.QueryRowContext(ctx, `UPDATE users SET revision=revision+1 WHERE id=$1 RETURNING revision`, c.owner).Scan(&rev); err != nil {
			return err
		}
		if _, err = tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,owner_id,deleted_at,revision) VALUES('project',$1,$2,coalesce($3::timestamptz,now()),$4) ON CONFLICT(kind,id) DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, c.id, c.owner, deletedAt, rev); err != nil {
			return err
		}
	}

	if _, err := tx.ExecContext(ctx, `INSERT INTO space_tombstones(id,owner_id,deleted_at) SELECT id,owner_id,coalesce($2::timestamptz,now()) FROM spaces WHERE id=$1
ON CONFLICT (id) DO UPDATE SET deleted_at=GREATEST(space_tombstones.deleted_at,EXCLUDED.deleted_at)`, id, deletedAt); err != nil {
		return err
	}
	_, err = tx.ExecContext(ctx, `DELETE FROM spaces WHERE id=$1`, id)
	return err
}

// What the server knows about a space ID, for the caller's account.
type spaceKind int

const (
	unknownSpace spaceKind = iota
	liveSpace              // reachable through the caller's membership
	deletedSpace           // the caller's tombstone
	foreignSpace           // another account's space or tombstone
)

func spaceKindOf(ctx context.Context, tx *sql.Tx, userID, id string) (kind spaceKind, role string, at time.Time, err error) {
	var member sql.NullString
	err = tx.QueryRowContext(ctx, `SELECT s.updated_at,m.role FROM spaces s LEFT JOIN space_memberships m ON m.space_id=s.id AND m.user_id=$2 WHERE s.id=$1`, id, userID).Scan(&at, &member)
	if err == nil {
		if !member.Valid {
			return foreignSpace, "", at, nil
		}
		return liveSpace, member.String, at, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return unknownSpace, "", at, err
	}
	var owner string
	err = tx.QueryRowContext(ctx, `SELECT owner_id::text,deleted_at FROM space_tombstones WHERE id=$1`, id).Scan(&owner, &at)
	switch {
	case errors.Is(err, sql.ErrNoRows):
		return unknownSpace, "", at, nil
	case err != nil:
		return unknownSpace, "", at, err
	case owner != userID:
		return foreignSpace, "", at, nil
	}
	return deletedSpace, "", at, nil
}

// syncSpaces merges a client's spaces into the account's: for every space the
// latest change wins, deletions included. A space the server never saw is
// created with the client's ID; one deleted after the client's change stays
// deleted. Times after the database's clock count as now, so a device whose
// clock runs ahead cannot win every later change. IDs of other accounts are
// returned as rejected and left untouched.
func syncSpaces(ctx context.Context, tx *sql.Tx, userID string, c cloud.Command) (any, bool, error) {
	for _, s := range c.Spaces {
		if !validFields(s.Name, s.Palette, s.Prompt) || s.UpdatedAt.IsZero() {
			return nil, false, cloud.ErrInvalid
		}
	}
	for _, d := range c.Deleted {
		if d.DeletedAt.IsZero() {
			return nil, false, cloud.ErrInvalid
		}
	}
	var now time.Time
	if err := tx.QueryRowContext(ctx, `SELECT now()`).Scan(&now); err != nil {
		return nil, false, err
	}
	clamp := func(t time.Time) time.Time {
		if t.After(now) {
			return now
		}
		return t
	}
	wrote := false
	rejected := []string{}
	for _, d := range c.Deleted {
		at := clamp(d.DeletedAt)
		kind, role, current, err := spaceKindOf(ctx, tx, userID, d.ID)
		if err != nil {
			return nil, false, err
		}
		switch {
		case kind == foreignSpace:
			rejected = append(rejected, d.ID)
		case kind == liveSpace && role == "owner" && !at.Before(current):
			if err = deleteSpace(ctx, tx, d.ID, &at); err != nil {
				return nil, false, err
			}
			wrote = true
		case kind == deletedSpace && at.After(current):
			if _, err = tx.ExecContext(ctx, `UPDATE space_tombstones SET deleted_at=$2 WHERE id=$1`, d.ID, at); err != nil {
				return nil, false, err
			}
		}
	}
	for _, s := range c.Spaces {
		at := clamp(s.UpdatedAt)
		kind, _, current, err := spaceKindOf(ctx, tx, userID, s.ID)
		if err != nil {
			return nil, false, err
		}
		switch kind {
		case foreignSpace:
			rejected = append(rejected, s.ID)
		case liveSpace:
			if !at.After(current) {
				continue
			}
			// The same fields with a later time only move the time.
			res, err := tx.ExecContext(ctx, `UPDATE spaces SET name=$2,palette=$3,prompt=$4,version=version+1,updated_at=$5 WHERE id=$1 AND (name,palette,prompt) IS DISTINCT FROM ($2::text,$3::integer,$4::text)`, s.ID, strings.TrimSpace(s.Name), s.Palette, s.Prompt, at)
			if err != nil {
				return nil, false, err
			}
			if n, _ := res.RowsAffected(); n > 0 {
				wrote = true
			} else if _, err = tx.ExecContext(ctx, `UPDATE spaces SET updated_at=$2 WHERE id=$1`, s.ID, at); err != nil {
				return nil, false, err
			}
		case deletedSpace:
			if !at.After(current) {
				continue
			}
			if _, err = tx.ExecContext(ctx, `DELETE FROM space_tombstones WHERE id=$1`, s.ID); err != nil {
				return nil, false, err
			}
			fallthrough
		case unknownSpace:
			if err = insertSpace(ctx, tx, userID, s.ID, s.Name, s.Palette, s.Prompt, &at); err != nil {
				return nil, false, err
			}
			wrote = true
		}
	}
	spaces, err := spaceList(ctx, tx, userID, "")
	if err != nil {
		return nil, false, err
	}
	deleted, err := tombstones(ctx, tx, userID)
	if err != nil {
		return nil, false, err
	}
	return cloud.SyncResult{Spaces: spaces, Deleted: deleted, Rejected: rejected}, wrote, nil
}

func tombstones(ctx context.Context, tx *sql.Tx, userID string) ([]cloud.Tombstone, error) {
	rows, err := tx.QueryContext(ctx, `SELECT id::text,deleted_at FROM space_tombstones WHERE owner_id=$1 ORDER BY id`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []cloud.Tombstone{}
	for rows.Next() {
		var t cloud.Tombstone
		if err = rows.Scan(&t.ID, &t.DeletedAt); err != nil {
			return nil, err
		}
		t.DeletedAt = t.DeletedAt.UTC()
		result = append(result, t)
	}
	return result, rows.Err()
}
