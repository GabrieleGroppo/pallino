package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

func validName(s string) bool {
	return utf8.ValidString(s) && len(strings.TrimSpace(s)) > 0 && utf8.RuneCountInString(s) <= 100 && !strings.ContainsAny(s, "\x00\r\n")
}
func validSpace(c cloud.Command) bool {
	return validFields(c.Name, c.Palette, c.Prompt)
}
func validFields(name string, palette int, prompt string) bool {
	return validName(name) && cloud.ValidPalette(palette) && utf8.ValidString(prompt) && utf8.RuneCountInString(prompt) <= 10000 && !strings.ContainsRune(prompt, 0)
}

// Access to a space always goes through a membership: the owner's, made with
// the space, or a member's, made by accepting an invitation (members.go).
func membership(ctx context.Context, tx *sql.Tx, userID, spaceID string) (string, error) {
	var role string
	err := tx.QueryRowContext(ctx, `SELECT role FROM space_memberships WHERE space_id=$1 AND user_id=$2`, spaceID, userID).Scan(&role)
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrNotFound
	}
	return role, err
}

// spaceList reads the spaces an account is in, or the one with that ID, as the account sees them: its role, its
// membership, and its own look over the space's palette.
func spaceList(ctx context.Context, tx *sql.Tx, userID, id string) ([]cloud.Space, error) {
	rows, err := tx.QueryContext(ctx, `SELECT s.id::text,s.name,coalesce(m.look_palette,s.palette),m.look_updated_at,s.prompt,s.version,m.role,m.id::text,s.updated_at FROM spaces s JOIN space_memberships m ON m.space_id=s.id WHERE m.user_id=$1 AND ($2='' OR s.id=nullif($2,'')::uuid) ORDER BY s.id`, userID, id)
	if err != nil {
		return nil, err
	}
	result := []cloud.Space{}
	for rows.Next() {
		var v cloud.Space
		var chosen sql.NullTime
		if err = rows.Scan(&v.ID, &v.Name, &v.Palette, &chosen, &v.Prompt, &v.Version, &v.Role, &v.MembershipID, &v.UpdatedAt); err != nil {
			rows.Close()
			return nil, err
		}
		v.UpdatedAt = v.UpdatedAt.UTC()
		if chosen.Valid {
			v.Look = &cloud.Look{Palette: v.Palette, UpdatedAt: chosen.Time.UTC()}
		}
		result = append(result, v)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return nil, err
	}
	// Who owns each space and who is in it; membersOf puts the owner first.
	for i := range result {
		if result[i].Members, err = membersOf(ctx, tx, result[i].ID); err != nil {
			return nil, err
		}
		if len(result[i].Members) > 0 {
			result[i].Owner = result[i].Members[0].Username
		}
	}
	return result, nil
}

// insertSpace creates a space with its owner membership. A nil updatedAt is
// the database's now().
func insertSpace(ctx context.Context, tx *sql.Tx, w *writing, userID, id, name string, palette int, prompt string, updatedAt *time.Time) error {
	if _, err := tx.ExecContext(ctx, `INSERT INTO spaces(id,owner_id,name,palette,prompt,updated_at) VALUES($1,$2,$3,$4,$5,coalesce($6::timestamptz,now()))`, id, userID, strings.TrimSpace(name), palette, prompt, updatedAt); err != nil {
		return err
	}
	if _, err := tx.ExecContext(ctx, `INSERT INTO space_memberships(space_id,user_id,name,role) SELECT $1,id,username,'owner' FROM users WHERE id=$2`, id, userID); err != nil {
		return err
	}
	return changedSpace(ctx, tx, w, id)
}

// changedSpace takes a revision for a change of a space's metadata, and moves the head of its members to it: the
// space travels in every snapshot, and the head is what wakes their devices.
func changedSpace(ctx context.Context, tx *sql.Tx, w *writing, id string) error {
	rev, err := w.next(ctx, tx)
	if err != nil {
		return err
	}
	return w.touchSpace(ctx, tx, id, rev)
}

// setLook keeps the icon and colour an account chose for a space it is in, if it chose them after the ones it has.
// Only that account sees them: the revision is its own, and no other member's device is woken. The same palette with
// a later time only moves the time.
func setLook(ctx context.Context, tx *sql.Tx, w *writing, userID, spaceID string, look cloud.Look) error {
	var changed bool
	err := tx.QueryRowContext(ctx, `UPDATE space_memberships m SET look_palette=$3,look_updated_at=$4 FROM space_memberships old
WHERE m.space_id=$1 AND m.user_id=$2 AND old.id=m.id AND (m.look_updated_at IS NULL OR m.look_updated_at<$4) RETURNING old.look_palette IS DISTINCT FROM $3`,
		spaceID, userID, look.Palette, look.UpdatedAt).Scan(&changed)
	if errors.Is(err, sql.ErrNoRows) || (err == nil && !changed) {
		return nil
	}
	if err != nil {
		return err
	}
	rev, err := w.next(ctx, tx)
	if err != nil {
		return err
	}
	return w.touchUser(ctx, tx, userID, rev)
}

// deleteSpace removes a space and leaves a tombstone for every member, with reason "deleted", keeping the latest
// deletion time. A nil deletedAt is the database's now(). The members are touched before their memberships go
// with the cascade, and the hashes of its images are released for the cleanup before their rows go with it.
func deleteSpace(ctx context.Context, tx *sql.Tx, w *writing, id string, deletedAt *time.Time) error {
	rev, err := w.next(ctx, tx)
	if err != nil {
		return err
	}
	if err = w.touchSpace(ctx, tx, id, rev); err != nil {
		return err
	}
	// Record every cascaded content deletion before its live row disappears, in the space it was in.
	if err = endSpaceContent(ctx, tx, id, deletedAt, rev); err != nil {
		return err
	}
	// Its images go with it; whether another space holds each file is for the cleanup to ask (blobs.go).
	if _, err = tx.ExecContext(ctx, `INSERT INTO released_blobs(sha256) SELECT sha256 FROM blobs WHERE space_id=$1 ON CONFLICT DO NOTHING`, id); err != nil {
		return err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO space_tombstones(id,user_id,deleted_at,reason,owned) SELECT space_id,user_id,coalesce($2::timestamptz,now()),'deleted',role='owner' FROM space_memberships WHERE space_id=$1
ON CONFLICT (id,user_id) DO UPDATE SET deleted_at=GREATEST(space_tombstones.deleted_at,EXCLUDED.deleted_at),reason='deleted',owned=EXCLUDED.owned`, id, deletedAt); err != nil {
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
	// The caller's own tombstone first: the others' only say that the ID is taken.
	var mine bool
	err = tx.QueryRowContext(ctx, `SELECT user_id=$2,deleted_at FROM space_tombstones WHERE id=$1 ORDER BY user_id=$2 DESC LIMIT 1`, id, userID).Scan(&mine, &at)
	switch {
	case errors.Is(err, sql.ErrNoRows):
		return unknownSpace, "", at, nil
	case err != nil:
		return unknownSpace, "", at, err
	case !mine:
		return foreignSpace, "", at, nil
	}
	return deletedSpace, "", at, nil
}

// syncSpaces merges a client's spaces into the account's: for every space the
// latest change wins, deletions included. A space the server never saw is
// created with the client's ID; one deleted after the client's change stays
// deleted. Times after the database's clock count as now, so a device whose
// clock runs ahead cannot win every later change. IDs of spaces the caller
// is not in are returned as rejected and left untouched.
//
// Roles: only the owner changes or deletes a space (cloud.Can). What a member
// sends about the space is ignored, not rejected: rejected would tell its
// device to give its copy a new ID. The look is the member's own and is kept
// (setLook), whatever the time of the rest; the owner's is ignored, as its
// palette is the space's. Ignored too is the deletion of a space the caller
// left or was removed from. A deleted space comes back with a later copy only
// from its owner; for the others its ID is taken.
func syncSpaces(ctx context.Context, tx *sql.Tx, w *writing, userID string, c cloud.Command) (cloud.SyncResult, error) {
	for _, s := range c.Spaces {
		if !validFields(s.Name, s.Palette, s.Prompt) || s.UpdatedAt.IsZero() || (s.Look != nil && !s.Look.Valid()) {
			return cloud.SyncResult{}, cloud.ErrInvalid
		}
	}
	for _, d := range c.Deleted {
		if d.DeletedAt.IsZero() {
			return cloud.SyncResult{}, cloud.ErrInvalid
		}
	}
	var now time.Time
	if err := tx.QueryRowContext(ctx, `SELECT now()`).Scan(&now); err != nil {
		return cloud.SyncResult{}, err
	}
	clamp := func(t time.Time) time.Time {
		if t.After(now) {
			return now
		}
		return t
	}
	rejected := []string{}
	for _, d := range c.Deleted {
		at := clamp(d.DeletedAt)
		kind, role, current, err := spaceKindOf(ctx, tx, userID, d.ID)
		if err != nil {
			return cloud.SyncResult{}, err
		}
		switch {
		case kind == liveSpace && cloud.Can(role, cloud.ActDeleteSpace) && !at.Before(current):
			if err = deleteSpace(ctx, tx, w, d.ID, &at); err != nil {
				return cloud.SyncResult{}, err
			}
		case kind == foreignSpace:
			var mine bool
			if err = tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM space_tombstones WHERE id=$1 AND user_id=$2)`, d.ID, userID).Scan(&mine); err != nil {
				return cloud.SyncResult{}, err
			}
			if !mine {
				rejected = append(rejected, d.ID)
			}
		case kind == deletedSpace && at.After(current):
			if _, err = tx.ExecContext(ctx, `UPDATE space_tombstones SET deleted_at=$3 WHERE id=$1 AND user_id=$2 AND reason='deleted'`, d.ID, userID, at); err != nil {
				return cloud.SyncResult{}, err
			}
		}
	}
	for _, s := range c.Spaces {
		at := clamp(s.UpdatedAt)
		kind, role, current, err := spaceKindOf(ctx, tx, userID, s.ID)
		if err != nil {
			return cloud.SyncResult{}, err
		}
		switch kind {
		case foreignSpace:
			rejected = append(rejected, s.ID)
		case liveSpace:
			if s.Look != nil && cloud.Can(role, cloud.ActLook) {
				if err = setLook(ctx, tx, w, userID, s.ID, cloud.Look{Palette: s.Look.Palette, UpdatedAt: clamp(s.Look.UpdatedAt)}); err != nil {
					return cloud.SyncResult{}, err
				}
			}
			if !at.After(current) || !cloud.Can(role, cloud.ActSpaceMeta) {
				continue
			}
			// The same fields with a later time only move the time.
			res, err := tx.ExecContext(ctx, `UPDATE spaces SET name=$2,palette=$3,prompt=$4,version=version+1,updated_at=$5 WHERE id=$1 AND (name,palette,prompt) IS DISTINCT FROM ($2::text,$3::integer,$4::text)`, s.ID, strings.TrimSpace(s.Name), s.Palette, s.Prompt, at)
			if err != nil {
				return cloud.SyncResult{}, err
			}
			if n, _ := res.RowsAffected(); n > 0 {
				if err = changedSpace(ctx, tx, w, s.ID); err != nil {
					return cloud.SyncResult{}, err
				}
			} else if _, err = tx.ExecContext(ctx, `UPDATE spaces SET updated_at=$2 WHERE id=$1`, s.ID, at); err != nil {
				return cloud.SyncResult{}, err
			}
		case deletedSpace:
			if !at.After(current) {
				continue
			}
			res, err := tx.ExecContext(ctx, `DELETE FROM space_tombstones WHERE id=$1 AND user_id=$2 AND owned AND reason='deleted'`, s.ID, userID)
			if err != nil {
				return cloud.SyncResult{}, err
			}
			if n, _ := res.RowsAffected(); n == 0 {
				rejected = append(rejected, s.ID)
				continue
			}
			fallthrough
		case unknownSpace:
			if err = insertSpace(ctx, tx, w, userID, s.ID, s.Name, s.Palette, s.Prompt, &at); err != nil {
				return cloud.SyncResult{}, err
			}
		}
	}
	spaces, err := spaceList(ctx, tx, userID, "")
	if err != nil {
		return cloud.SyncResult{}, err
	}
	deleted, err := tombstones(ctx, tx, userID)
	if err != nil {
		return cloud.SyncResult{}, err
	}
	return cloud.SyncResult{Spaces: spaces, Deleted: deleted, Rejected: rejected}, nil
}

func tombstones(ctx context.Context, tx *sql.Tx, userID string) ([]cloud.Tombstone, error) {
	rows, err := tx.QueryContext(ctx, `SELECT id::text,deleted_at,reason FROM space_tombstones WHERE user_id=$1 ORDER BY id`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []cloud.Tombstone{}
	for rows.Next() {
		var t cloud.Tombstone
		if err = rows.Scan(&t.ID, &t.DeletedAt, &t.Reason); err != nil {
			return nil, err
		}
		t.DeletedAt = t.DeletedAt.UTC()
		result = append(result, t)
	}
	return result, rows.Err()
}
