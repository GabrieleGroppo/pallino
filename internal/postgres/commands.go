package postgres

import (
	"context"
	"database/sql"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

func execute(ctx context.Context, tx *sql.Tx, p cloud.Principal, c cloud.Command) (any, bool, error) {
	switch c.Op {
	case "account.revision":
		var revision int64
		err := tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, p.UserID).Scan(&revision)
		return revision, false, err
	case "sync":
		return syncContent(ctx, tx, p.UserID, c)
	case "devices.register":
		if p.SessionID == "" || len(c.DeviceToken) > 4096 || strings.TrimSpace(c.DeviceToken) == "" {
			return nil, false, cloud.ErrInvalid
		}
		_, err := tx.ExecContext(ctx, `INSERT INTO push_devices(token,session_id) VALUES($1,$2) ON CONFLICT(token) DO UPDATE SET session_id=EXCLUDED.session_id,updated_at=now()`, c.DeviceToken, p.SessionID)
		return nil, false, err
	case "devices.delete":
		_, err := tx.ExecContext(ctx, `DELETE FROM push_devices WHERE session_id=$1`, p.SessionID)
		return nil, false, err
	case "spaces.list":
		list, err := spaceList(ctx, tx, p.UserID, "")
		return list, false, err
	case "spaces.sync":
		return syncSpaces(ctx, tx, p.UserID, c)
	case "spaces.create":
		if !validSpace(c) {
			return nil, false, cloud.ErrInvalid
		}
		var id string
		if err := tx.QueryRowContext(ctx, `SELECT gen_random_uuid()::text`).Scan(&id); err != nil {
			return nil, false, err
		}
		if err := insertSpace(ctx, tx, p.UserID, id, c.Name, c.Palette, c.Prompt, nil); err != nil {
			return nil, false, err
		}
		list, err := spaceList(ctx, tx, p.UserID, id)
		if err != nil {
			return nil, false, err
		}
		return list[0], true, nil
	}
	role, err := membership(ctx, tx, p.UserID, c.SpaceID)
	if err != nil {
		return nil, false, err
	}
	switch c.Op {
	case "spaces.get":
		list, err := spaceList(ctx, tx, p.UserID, c.SpaceID)
		if err != nil {
			return nil, false, err
		}
		return list[0], false, nil
	case "spaces.update":
		// Any membership may edit metadata, so future members need no change here.
		if !validSpace(c) || c.Version < 1 {
			return nil, false, cloud.ErrInvalid
		}
		res, err := tx.ExecContext(ctx, `UPDATE spaces SET name=$1,palette=$2,prompt=$3,version=version+1,updated_at=now() WHERE id=$4 AND version=$5`, strings.TrimSpace(c.Name), c.Palette, c.Prompt, c.SpaceID, c.Version)
		if err != nil {
			return nil, false, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, false, cloud.ErrConflict
		}
		list, err := spaceList(ctx, tx, p.UserID, c.SpaceID)
		if err != nil {
			return nil, false, err
		}
		return list[0], true, nil
	case "spaces.delete":
		if role != "owner" {
			return nil, false, cloud.ErrForbidden
		}
		return nil, true, deleteSpace(ctx, tx, c.SpaceID, nil)
	}
	return nil, false, cloud.ErrNotFound
}
