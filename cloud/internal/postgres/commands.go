package postgres

import (
	"context"
	"database/sql"
	"strings"

	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// execute routes a Command to the function of its area. w is nil for the read-only ops (readOnlyOps); every op
// that changes a space takes a revision and touches its members through w.
func execute(ctx context.Context, tx *sql.Tx, p cloud.Principal, w *writing, c cloud.Command) (any, error) {
	switch c.Op {
	case "account.revision":
		var revision int64
		err := tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, p.UserID).Scan(&revision)
		return revision, err
	case "devices.register":
		if p.SessionID == "" || len(c.DeviceToken) > 4096 || strings.TrimSpace(c.DeviceToken) == "" {
			return nil, cloud.ErrInvalid
		}
		_, err := tx.ExecContext(ctx, `INSERT INTO push_devices(token,session_id) VALUES($1,$2) ON CONFLICT(token) DO UPDATE SET session_id=EXCLUDED.session_id,updated_at=now()`, c.DeviceToken, p.SessionID)
		return nil, err
	case "devices.delete":
		_, err := tx.ExecContext(ctx, `DELETE FROM push_devices WHERE session_id=$1`, p.SessionID)
		return nil, err
	case "spaces.list":
		return spaceList(ctx, tx, p.UserID, "")
	case "spaces.sync":
		return syncSpaces(ctx, tx, w, p.UserID, c)
	case "spaces.create":
		if !validSpace(c) {
			return nil, cloud.ErrInvalid
		}
		var id string
		if err := tx.QueryRowContext(ctx, `SELECT gen_random_uuid()::text`).Scan(&id); err != nil {
			return nil, err
		}
		if err := insertSpace(ctx, tx, w, p.UserID, id, c.Name, c.Palette, c.Prompt, nil); err != nil {
			return nil, err
		}
		list, err := spaceList(ctx, tx, p.UserID, id)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	}
	role, err := membership(ctx, tx, p.UserID, c.SpaceID)
	if err != nil {
		return nil, err
	}
	switch c.Op {
	case "spaces.get":
		list, err := spaceList(ctx, tx, p.UserID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	case "spaces.update":
		if !validSpace(c) || c.Version < 1 {
			return nil, cloud.ErrInvalid
		}
		if !cloud.Can(role, cloud.ActSpaceMeta) {
			return nil, cloud.ErrForbidden
		}
		res, err := tx.ExecContext(ctx, `UPDATE spaces SET name=$1,palette=$2,prompt=$3,version=version+1,updated_at=now() WHERE id=$4 AND version=$5`, strings.TrimSpace(c.Name), c.Palette, c.Prompt, c.SpaceID, c.Version)
		if err != nil {
			return nil, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, cloud.ErrConflict
		}
		if err = changedSpace(ctx, tx, w, c.SpaceID); err != nil {
			return nil, err
		}
		list, err := spaceList(ctx, tx, p.UserID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	case "spaces.delete":
		if !cloud.Can(role, cloud.ActDeleteSpace) {
			return nil, cloud.ErrForbidden
		}
		return nil, deleteSpace(ctx, tx, w, c.SpaceID, nil)
	}
	return nil, cloud.ErrNotFound
}
