package postgres

import (
	"context"
	"crypto/rand"
	"database/sql"
	"errors"
	"fmt"
	"math/big"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

func pairing(ctx context.Context, tx *sql.Tx, p cloud.Principal, c cloud.Command) (any, error) {
	if c.Op == "preview" || c.Op == "pair.create" {
		var inviteID, spaceID, spaceName, sender string
		var recovery *string
		var expires time.Time
		err := tx.QueryRowContext(ctx, `SELECT i.id::text,i.space_id::text,s.name,u.username,i.recovery_membership_id::text,i.expires_at FROM space_invitations i JOIN spaces s ON s.id=i.space_id JOIN users u ON u.id=s.owner_id WHERE i.digest=$1 AND i.active AND i.expires_at>now()`, auth.TokenHash(c.Secret)).Scan(&inviteID, &spaceID, &spaceName, &sender, &recovery, &expires)
		if errors.Is(err, sql.ErrNoRows) {
			return nil, cloud.ErrExpired
		}
		if err != nil {
			return nil, err
		}
		if c.Op == "preview" {
			return map[string]any{"space_id": spaceID, "space_name": spaceName, "sender": sender, "expires_at": expires, "recovery": recovery != nil}, nil
		}
		if p.MembershipID != "" {
			return nil, cloud.ErrForbidden
		}
		if p.UserID != "" {
			if recovery != nil {
				return nil, cloud.ErrForbidden
			}
			m, err := membership(ctx, tx, p, spaceID)
			if err == nil {
				if m.Role == "owner" {
					return nil, cloud.ErrForbidden
				}
				return map[string]string{"status": "already_member", "membership_id": m.ID}, nil
			}
			if !errors.Is(err, cloud.ErrNotFound) {
				return nil, err
			}
		}
		var count int
		if err = tx.QueryRowContext(ctx, `SELECT count(*) FROM pairings WHERE invitation_id=$1`, inviteID).Scan(&count); err != nil {
			return nil, err
		}
		if count >= 100 {
			return nil, cloud.ErrLimited
		}
		if err = tx.QueryRowContext(ctx, `SELECT count(*) FROM pairings WHERE invitation_id=$1 AND status='pending' AND expires_at>now()`, inviteID).Scan(&count); err != nil {
			return nil, err
		}
		if count >= 10 {
			return nil, cloud.ErrLimited
		}
		var code string
		for {
			n, err := rand.Int(rand.Reader, big.NewInt(100000000))
			if err != nil {
				return nil, err
			}
			code = fmt.Sprintf("%08d", n.Int64())
			var used bool
			if err = tx.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM pairings WHERE invitation_id=$1 AND code=$2)`, inviteID, code).Scan(&used); err != nil {
				return nil, err
			}
			if !used {
				break
			}
		}
		var out cloud.Pairing
		err = tx.QueryRowContext(ctx, `INSERT INTO pairings(invitation_id,user_id,digest,code,name,expires_at) VALUES($1,nullif($2,'')::uuid,$3,$4,$5,least($6,now()+interval '10 minutes')) RETURNING id::text,name,code,status,expires_at`, inviteID, p.UserID, auth.TokenHash(c.RequestSecret), code, "Ospite "+code, expires).Scan(&out.ID, &out.Name, &out.Code, &out.Status, &out.ExpiresAt)
		return out, err
	}
	var out cloud.Pairing
	var userID *string
	var active bool
	var invitationExpiry time.Time
	err := tx.QueryRowContext(ctx, `SELECT p.id::text,p.name,p.code,p.status,p.expires_at,p.claim_until,p.membership_id::text,p.user_id::text,i.active,i.expires_at FROM pairings p JOIN space_invitations i ON i.id=p.invitation_id WHERE p.id=$1 AND p.digest=$2`, c.ID, auth.TokenHash(c.RequestSecret)).Scan(&out.ID, &out.Name, &out.Code, &out.Status, &out.ExpiresAt, &out.ClaimUntil, &out.MembershipID, &userID, &active, &invitationExpiry)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, cloud.ErrNotFound
	}
	if err != nil {
		return nil, err
	}
	if out.Status == "pending" && (!active || !time.Now().Before(out.ExpiresAt) || !time.Now().Before(invitationExpiry)) {
		out.Status = "expired"
	}
	if out.Status == "approved" && userID == nil && (out.ClaimUntil == nil || !time.Now().Before(*out.ClaimUntil)) {
		out.Status = "expired"
	}
	if c.Op == "pair.status" {
		return out, nil
	}
	if c.Op != "pair.claim" {
		return nil, cloud.ErrNotFound
	}
	if out.Status != "approved" || userID != nil || out.MembershipID == nil {
		return nil, cloud.ErrConflict
	}
	t, err := issue(ctx, tx, "", *out.MembershipID)
	if err != nil {
		return nil, err
	}
	_, err = tx.ExecContext(ctx, `UPDATE pairings SET status='claimed' WHERE id=$1`, out.ID)
	return t, err
}
func decide(ctx context.Context, tx *sql.Tx, c cloud.Command) (any, error) {
	var invite, status string
	var user, recovery *string
	var expires time.Time
	var active bool
	err := tx.QueryRowContext(ctx, `SELECT p.invitation_id::text,p.status,p.user_id::text,i.recovery_membership_id::text,least(p.expires_at,i.expires_at),i.active FROM pairings p JOIN space_invitations i ON i.id=p.invitation_id WHERE p.id=$1 AND i.space_id=$2`, c.ID, c.SpaceID).Scan(&invite, &status, &user, &recovery, &expires, &active)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, cloud.ErrNotFound
	}
	if err != nil {
		return nil, err
	}
	if status != "pending" || !active || !time.Now().Before(expires) {
		return nil, cloud.ErrConflict
	}
	if c.Op == "pairings.reject" {
		_, err = tx.ExecContext(ctx, `UPDATE pairings SET status='rejected' WHERE id=$1`, c.ID)
		return nil, err
	}
	if !validName(c.Name) {
		return nil, cloud.ErrInvalid
	}
	var memberID string
	if recovery != nil {
		if user != nil {
			return nil, cloud.ErrForbidden
		}
		memberID = *recovery
		if _, err = tx.ExecContext(ctx, `DELETE FROM auth_sessions WHERE membership_id=$1`, memberID); err != nil {
			return nil, err
		}
		// An older approved-but-unclaimed recovery must not reissue a revoked key.
		if _, err = tx.ExecContext(ctx, `UPDATE pairings SET status='rejected' WHERE membership_id=$1 AND status='approved'`, memberID); err != nil {
			return nil, err
		}
		if _, err = tx.ExecContext(ctx, `UPDATE space_memberships SET name=$1 WHERE id=$2 AND user_id IS NULL`, strings.TrimSpace(c.Name), memberID); err != nil {
			return nil, err
		}
	} else {
		if user != nil {
			var existing string
			err = tx.QueryRowContext(ctx, `SELECT id::text FROM space_memberships WHERE space_id=$1 AND user_id=$2`, c.SpaceID, *user).Scan(&existing)
			if err == nil {
				_, err = tx.ExecContext(ctx, `UPDATE pairings SET status='approved',membership_id=$1 WHERE id=$2`, existing, c.ID)
				return map[string]string{"membership_id": existing}, err
			}
			if !errors.Is(err, sql.ErrNoRows) {
				return nil, err
			}
		}
		err = tx.QueryRowContext(ctx, `INSERT INTO space_memberships(space_id,user_id,name,role) VALUES($1,$2,$3,'member') RETURNING id::text`, c.SpaceID, user, strings.TrimSpace(c.Name)).Scan(&memberID)
		if err != nil {
			return nil, err
		}
	}
	if _, err = tx.ExecContext(ctx, `UPDATE space_invitations SET active=false WHERE id=$1`, invite); err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `UPDATE pairings SET status='rejected' WHERE invitation_id=$1 AND status='pending' AND id<>$2`, invite, c.ID); err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `UPDATE pairings SET status='approved',membership_id=$1,claim_until=now()+interval '10 minutes' WHERE id=$2`, memberID, c.ID); err != nil {
		return nil, err
	}
	if err = bump(ctx, tx, c.SpaceID); err != nil {
		return nil, err
	}
	return map[string]string{"membership_id": memberID}, nil
}
