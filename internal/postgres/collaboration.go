package postgres

import (
	"context"
	"database/sql"
	"errors"
	"net/url"
	"strings"
	"unicode/utf8"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/jackc/pgx/v5/pgconn"
)

func validName(s string) bool {
	return utf8.ValidString(s) && len(strings.TrimSpace(s)) > 0 && utf8.RuneCountInString(s) <= 100 && !strings.ContainsAny(s, "\x00\r\n")
}
func validSpace(c cloud.Command) bool {
	return validName(c.Name) && c.Palette >= 0 && c.Palette <= 7 && utf8.ValidString(c.Prompt) && utf8.RuneCountInString(c.Prompt) <= 10000 && !strings.ContainsRune(c.Prompt, 0)
}
func membership(ctx context.Context, tx *sql.Tx, p cloud.Principal, spaceID string) (cloud.Member, error) {
	var m cloud.Member
	err := tx.QueryRowContext(ctx, `SELECT id::text,user_id::text,name,role FROM space_memberships WHERE space_id=$1 AND ((user_id=nullif($2,'')::uuid) OR (id=nullif($3,'')::uuid AND user_id IS NULL))`, spaceID, p.UserID, p.MembershipID).Scan(&m.ID, &m.UserID, &m.Name, &m.Role)
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrNotFound
	}
	return m, err
}
func spaceList(ctx context.Context, tx *sql.Tx, p cloud.Principal, id string) ([]cloud.Space, error) {
	rows, err := tx.QueryContext(ctx, `SELECT s.id::text,s.name,s.palette,s.prompt,s.version,m.role,m.id::text FROM spaces s JOIN space_memberships m ON m.space_id=s.id WHERE (m.user_id=nullif($1,'')::uuid OR (m.id=nullif($2,'')::uuid AND m.user_id IS NULL)) AND ($3='' OR s.id=nullif($3,'')::uuid) ORDER BY s.id`, p.UserID, p.MembershipID, id)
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
var readOnlyOps = map[string]bool{"spaces.list": true, "spaces.get": true, "members.list": true, "invitations.list": true, "pairings.list": true, "preview": true, "pair.status": true}

// Execute checks authorization within the same transaction as the command.
// Writes take the shared lock, so in-flight writes cannot bypass revocation.
func (s *Store) Execute(ctx context.Context, digest []byte, c cloud.Command) (any, error) {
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
	var p cloud.Principal
	public := c.Op == "preview" || c.Op == "pair.create" || c.Op == "pair.status" || c.Op == "pair.claim"
	if len(digest) > 0 {
		p, err = principal(ctx, tx, digest)
		if err != nil {
			return nil, err
		}
	} else if !public {
		return nil, cloud.ErrUnauthorized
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
	if strings.HasPrefix(c.Op, "pair.") || c.Op == "preview" {
		return pairing(ctx, tx, p, c)
	}
	if c.Op == "spaces.list" {
		return spaceList(ctx, tx, p, "")
	}
	if c.Op == "spaces.create" {
		if p.UserID == "" {
			return nil, cloud.ErrForbidden
		}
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
		list, err := spaceList(ctx, tx, p, id)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	}
	m, err := membership(ctx, tx, p, c.SpaceID)
	if err != nil {
		return nil, err
	}
	switch c.Op {
	case "spaces.get":
		list, err := spaceList(ctx, tx, p, c.SpaceID)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	case "spaces.update":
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
		list, err := spaceList(ctx, tx, p, c.SpaceID)
		if err != nil {
			return nil, err
		}
		return list[0], nil
	case "members.list":
		rows, err := tx.QueryContext(ctx, `SELECT id::text,user_id::text,name,role FROM space_memberships WHERE space_id=$1 ORDER BY id`, c.SpaceID)
		if err != nil {
			return nil, err
		}
		defer rows.Close()
		out := []cloud.Member{}
		for rows.Next() {
			var v cloud.Member
			if err = rows.Scan(&v.ID, &v.UserID, &v.Name, &v.Role); err != nil {
				return nil, err
			}
			out = append(out, v)
		}
		return out, rows.Err()
	case "members.delete":
		if m.Role != "owner" && m.ID != c.ID {
			return nil, cloud.ErrForbidden
		}
		res, err := tx.ExecContext(ctx, `DELETE FROM space_memberships WHERE id=$1 AND space_id=$2 AND role<>'owner'`, c.ID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, cloud.ErrNotFound
		}
		return nil, bump(ctx, tx, c.SpaceID)
	}
	if m.Role != "owner" || p.UserID == "" {
		return nil, cloud.ErrForbidden
	}
	switch c.Op {
	case "spaces.delete":
		_, err = tx.ExecContext(ctx, `DELETE FROM spaces WHERE id=$1`, c.SpaceID)
		return nil, err
	case "members.rename":
		if !validName(c.Name) {
			return nil, cloud.ErrInvalid
		}
		res, err := tx.ExecContext(ctx, `UPDATE space_memberships SET name=$1 WHERE id=$2 AND space_id=$3`, strings.TrimSpace(c.Name), c.ID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, cloud.ErrNotFound
		}
		return nil, bump(ctx, tx, c.SpaceID)
	case "invitations.create":
		if c.RecoveryID != "" {
			var ok bool
			if err = tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM space_memberships WHERE id=$1 AND space_id=$2 AND user_id IS NULL AND role='member')`, c.RecoveryID, c.SpaceID).Scan(&ok); err != nil {
				return nil, err
			}
			if !ok {
				return nil, cloud.ErrNotFound
			}
		}
		var count int
		if err = tx.QueryRowContext(ctx, `SELECT count(*) FROM space_invitations WHERE space_id=$1 AND active AND expires_at>now()`, c.SpaceID).Scan(&count); err != nil {
			return nil, err
		}
		if count >= 20 {
			return nil, cloud.ErrLimited
		}
		token, digest := auth.NewToken()
		var out cloud.Invitation
		err = tx.QueryRowContext(ctx, `INSERT INTO space_invitations(space_id,digest,recovery_membership_id) VALUES($1,$2,nullif($3,'')::uuid) RETURNING id::text,expires_at,active,recovery_membership_id::text`, c.SpaceID, digest, c.RecoveryID).Scan(&out.ID, &out.ExpiresAt, &out.Active, &out.RecoveryMembershipID)
		out.Link = strings.TrimRight(c.PublicURL, "/") + "/invite#" + url.QueryEscape(token)
		return out, err
	case "invitations.list":
		rows, err := tx.QueryContext(ctx, `SELECT id::text,expires_at,(active AND expires_at>now()),recovery_membership_id::text FROM space_invitations WHERE space_id=$1 ORDER BY expires_at DESC LIMIT 100`, c.SpaceID)
		if err != nil {
			return nil, err
		}
		defer rows.Close()
		out := []cloud.Invitation{}
		for rows.Next() {
			var v cloud.Invitation
			if err = rows.Scan(&v.ID, &v.ExpiresAt, &v.Active, &v.RecoveryMembershipID); err != nil {
				return nil, err
			}
			out = append(out, v)
		}
		return out, rows.Err()
	case "invitations.delete":
		res, err := tx.ExecContext(ctx, `UPDATE space_invitations SET active=false WHERE id=$1 AND space_id=$2`, c.ID, c.SpaceID)
		if err != nil {
			return nil, err
		}
		n, _ := res.RowsAffected()
		if n == 0 {
			return nil, cloud.ErrNotFound
		}
		_, err = tx.ExecContext(ctx, `UPDATE pairings SET status='rejected' WHERE invitation_id=$1 AND status='pending'`, c.ID)
		return nil, err
	case "pairings.list":
		rows, err := tx.QueryContext(ctx, `SELECT p.id::text,p.name,p.code,p.status,p.expires_at,u.username FROM pairings p JOIN space_invitations i ON i.id=p.invitation_id LEFT JOIN users u ON u.id=p.user_id WHERE i.space_id=$1 AND i.active AND i.expires_at>now() AND p.status='pending' AND p.expires_at>now() ORDER BY p.expires_at LIMIT 200`, c.SpaceID)
		if err != nil {
			return nil, err
		}
		defer rows.Close()
		out := []cloud.Pairing{}
		for rows.Next() {
			var v cloud.Pairing
			if err = rows.Scan(&v.ID, &v.Name, &v.Code, &v.Status, &v.ExpiresAt, &v.Username); err != nil {
				return nil, err
			}
			out = append(out, v)
		}
		return out, rows.Err()
	case "pairings.approve", "pairings.reject":
		return decide(ctx, tx, c)
	}
	return nil, cloud.ErrNotFound
}
func bump(ctx context.Context, tx *sql.Tx, id string) error {
	_, err := tx.ExecContext(ctx, `UPDATE spaces SET version=version+1 WHERE id=$1`, id)
	return err
}
