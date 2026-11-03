package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"unicode/utf8"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/jackc/pgx/v5/pgconn"
)

func validName(s string) bool {
	return utf8.ValidString(s) && len(strings.TrimSpace(s)) > 0 && utf8.RuneCountInString(s) <= 100 && !strings.ContainsAny(s, "\x00\r\n")
}
func validSpace(c cloud.Command) bool {
	return validName(c.Name) && c.Palette >= 0 && c.Palette <= 7 && utf8.ValidString(c.Prompt) && utf8.RuneCountInString(c.Prompt) <= 10000 && !strings.ContainsRune(c.Prompt, 0)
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
	rows, err := tx.QueryContext(ctx, `SELECT s.id::text,s.name,s.palette,s.prompt,s.version,m.role,m.id::text FROM spaces s JOIN space_memberships m ON m.space_id=s.id WHERE m.user_id=$1 AND ($2='' OR s.id=nullif($2,'')::uuid) ORDER BY s.id`, userID, id)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []cloud.Space{}
	for rows.Next() {
		var v cloud.Space
		if err = rows.Scan(&v.ID, &v.Name, &v.Palette, &v.Prompt, &v.Version, &v.Role, &v.MembershipID); err != nil {
			return nil, err
		}
		result = append(result, v)
	}
	return result, rows.Err()
}

// readOnlyOps neither write nor notify. They read authorization and data from
// one snapshot without the shared lock: a read racing a revocation is
// equivalent to a read served just before it, and SSE checks stay concurrent.
var readOnlyOps = map[string]bool{"spaces.list": true, "spaces.get": true}

// Execute checks authorization within the same transaction as the command.
// Writes take the shared lock, so in-flight writes cannot bypass revocation.
func (s *Store) Execute(ctx context.Context, digest []byte, c cloud.Command) (any, error) {
	if len(digest) == 0 {
		return nil, cloud.ErrUnauthorized
	}
	var tx *sql.Tx
	var err error
	if readOnlyOps[c.Op] {
		tx, err = s.DB.BeginTx(ctx, &sql.TxOptions{Isolation: sql.LevelRepeatableRead, ReadOnly: true})
	} else {
		tx, err = s.locked(ctx)
	}
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()
	p, err := principal(ctx, tx, digest)
	if err != nil {
		return nil, err
	}
	result, err := execute(ctx, tx, p, c)
	if err != nil {
		var pe *pgconn.PgError
		if errors.As(err, &pe) && pe.Code == "23505" {
			return nil, cloud.ErrConflict
		}
		return nil, err
	}
	if !readOnlyOps[c.Op] {
		if _, err = tx.ExecContext(ctx, `SELECT pg_notify('pallino_changes',current_schema())`); err != nil {
			return nil, err
		}
	}
	if err = tx.Commit(); err != nil {
		return nil, err
	}
	return result, nil
}
func execute(ctx context.Context, tx *sql.Tx, p cloud.Principal, c cloud.Command) (any, error) {
	switch c.Op {
	case "spaces.list":
		return spaceList(ctx, tx, p.UserID, "")
	case "spaces.create":
		if !validSpace(c) {
			return nil, cloud.ErrInvalid
		}
		var id string
		if err := tx.QueryRowContext(ctx, `INSERT INTO spaces(owner_id,name,palette,prompt) VALUES($1,$2,$3,$4) RETURNING id::text`, p.UserID, strings.TrimSpace(c.Name), c.Palette, c.Prompt).Scan(&id); err != nil {
			return nil, err
		}
		if _, err := tx.ExecContext(ctx, `INSERT INTO space_memberships(space_id,user_id,name,role) SELECT $1,id,username,'owner' FROM users WHERE id=$2`, id, p.UserID); err != nil {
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
		// Any membership may edit metadata, so future members need no change here.
		if !validSpace(c) || c.Version < 1 {
			return nil, cloud.ErrInvalid
		}
		res, err := tx.ExecContext(ctx, `UPDATE spaces SET name=$1,palette=$2,prompt=$3,version=version+1 WHERE id=$4 AND version=$5`, strings.TrimSpace(c.Name), c.Palette, c.Prompt, c.SpaceID, c.Version)
		if err != nil {
			return nil, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, cloud.ErrConflict
		}
		list, err := spaceList(ctx, tx, p.UserID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	case "spaces.delete":
		if role != "owner" {
			return nil, cloud.ErrForbidden
		}
		_, err = tx.ExecContext(ctx, `DELETE FROM spaces WHERE id=$1`, c.SpaceID)
		return nil, err
	}
	return nil, cloud.ErrNotFound
}
