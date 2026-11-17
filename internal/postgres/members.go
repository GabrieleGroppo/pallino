package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Sharing: invitations and members (httpapi.SharingStore). Migrations 009 and 010.
//
// A membership is the only thing that gives access to a space: everything else in this package asks "is this
// account a member of this space?" through membership() in spaces.go, inside the transaction of what it is about
// to do. This file is the only one that adds and removes memberships, besides the creation and deletion of a space
// (spaces.go) and the deletion of an account (accounts.go).
//
// Every method here is a write through s.write (tx.go), except Invitations, PreviewInvitation and Members, which
// read through s.read. A write that changes who is in a space is a change of the space for everyone in it: it
// takes a revision and touches every member, the one who enters or leaves included (revisions.go), so that their
// devices are woken and the next round brings the new snapshot.

// CreateInvitation makes a pending invitation, valid for l.InvitationLife, keeping only the digest of its secret.
// An invitation is not part of the snapshot: it takes no revision and wakes nobody.
func (s *Store) CreateInvitation(ctx context.Context, token []byte, spaceID string, secretDigest []byte, l cloud.Limits) (cloud.Invitation, error) {
	var inv cloud.Invitation
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		if err := allowed(ctx, tx, p.UserID, spaceID, cloud.ActInvite); err != nil {
			return err
		}
		var pending int
		if err := tx.QueryRowContext(ctx, `SELECT count(*) FROM space_invitations WHERE space_id=$1 AND `+invitationPending, spaceID).Scan(&pending); err != nil {
			return err
		}
		if pending >= l.SpaceInvitations {
			return cloud.ErrSpaceFull
		}
		inv.SpaceID = spaceID
		return tx.QueryRowContext(ctx, `INSERT INTO space_invitations(space_id,digest,created_by,expires_at) VALUES($1,$2,$3,now()+make_interval(secs=>$4)) RETURNING id::text,created_at,expires_at`,
			spaceID, secretDigest, p.UserID, l.InvitationLife.Seconds()).Scan(&inv.ID, &inv.CreatedAt, &inv.ExpiresAt)
	})
	inv.CreatedAt, inv.ExpiresAt = inv.CreatedAt.UTC(), inv.ExpiresAt.UTC()
	return inv, err
}

// invitationPending is the condition of an invitation that can still be used, by the database's clock.
const invitationPending = `NOT revoked AND accepted_at IS NULL AND expires_at>now()`

func (s *Store) Invitations(ctx context.Context, token []byte, spaceID string) ([]cloud.Invitation, error) {
	list := []cloud.Invitation{}
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if err := allowed(ctx, tx, p.UserID, spaceID, cloud.ActInvite); err != nil {
			return err
		}
		rows, err := tx.QueryContext(ctx, `SELECT i.id::text,i.created_at,i.expires_at,coalesce(u.username,''),i.accepted_at,i.revoked,i.expires_at<=now()
FROM space_invitations i LEFT JOIN users u ON u.id=i.accepted_by WHERE i.space_id=$1 ORDER BY i.created_at DESC,i.id`, spaceID)
		if err != nil {
			return err
		}
		defer rows.Close()
		for rows.Next() {
			inv := cloud.Invitation{SpaceID: spaceID}
			var accepted sql.NullTime
			if err = rows.Scan(&inv.ID, &inv.CreatedAt, &inv.ExpiresAt, &inv.AcceptedBy, &accepted, &inv.Revoked, &inv.Expired); err != nil {
				return err
			}
			inv.CreatedAt, inv.ExpiresAt = inv.CreatedAt.UTC(), inv.ExpiresAt.UTC()
			if accepted.Valid {
				inv.AcceptedAt = accepted.Time.UTC()
			}
			list = append(list, inv)
		}
		return rows.Err()
	})
	return list, err
}

func (s *Store) RevokeInvitation(ctx context.Context, token []byte, spaceID, invitationID string) error {
	return s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		if err := allowed(ctx, tx, p.UserID, spaceID, cloud.ActInvite); err != nil {
			return err
		}
		res, err := tx.ExecContext(ctx, `UPDATE space_invitations SET revoked=true WHERE id=$1 AND space_id=$2 AND NOT revoked AND accepted_at IS NULL`, invitationID, spaceID)
		if err != nil {
			return err
		}
		if n, _ := res.RowsAffected(); n == 0 {
			return cloud.ErrNotFound
		}
		return nil
	})
}

// invitationBy finds an invitation by the digest of its secret, for update when forUpdate. ErrNotFound for a
// digest nobody issued; ErrGone for one revoked, used, or past its expiry by the database's clock.
func invitationBy(ctx context.Context, tx *sql.Tx, digest []byte, forUpdate bool) (id, spaceID string, expires time.Time, err error) {
	query := `SELECT id::text,space_id::text,expires_at,` + invitationPending + ` FROM space_invitations WHERE digest=$1`
	if forUpdate {
		query += ` FOR UPDATE`
	}
	var usable bool
	err = tx.QueryRowContext(ctx, query, digest).Scan(&id, &spaceID, &expires, &usable)
	switch {
	case errors.Is(err, sql.ErrNoRows):
		return "", "", expires, cloud.ErrNotFound
	case err != nil:
		return "", "", expires, err
	case !usable:
		return "", "", expires, cloud.ErrGone
	}
	return id, spaceID, expires.UTC(), nil
}

// PreviewInvitation and AcceptInvitation find the invitation by the digest of its secret, and both tell apart, in
// this order: no such digest (ErrNotFound); revoked, accepted or past expires_at by the database's clock (ErrGone).
func (s *Store) PreviewInvitation(ctx context.Context, token []byte, secretDigest []byte) (cloud.InvitationPreview, error) {
	var v cloud.InvitationPreview
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		var err error
		if _, v.SpaceID, v.ExpiresAt, err = invitationBy(ctx, tx, secretDigest, false); err != nil {
			return err
		}
		return tx.QueryRowContext(ctx, `SELECT s.name,s.palette,u.username,o.name,(SELECT count(*) FROM space_memberships WHERE space_id=s.id)
FROM spaces s JOIN space_memberships o ON o.space_id=s.id AND o.role='owner' JOIN users u ON u.id=o.user_id WHERE s.id=$1`, v.SpaceID).Scan(&v.SpaceName, &v.Palette, &v.OwnerUsername, &v.OwnerName, &v.Members)
	})
	return v, err
}

// AcceptInvitation, in one transaction:
//  1. finds the invitation (as above), locking its row;
//  2. ErrAlreadyMember when the caller is in the space: the invitation is not used up;
//  3. ErrSpaceFull at Limits.SpaceMembers;
//  4. takes a revision; inserts the membership with role member, the given name (the username when empty) and that
//     revision: it is what makes the whole content of the space travel to the new member at their next round
//     (pull.go);
//  5. deletes the caller's tombstone of this space, if they had left or been removed before;
//  6. marks the invitation accepted by the caller, now;
//  7. touches every member.
func (s *Store) AcceptInvitation(ctx context.Context, token []byte, secretDigest []byte, name string, l cloud.Limits) (cloud.Space, error) {
	var space cloud.Space
	err := s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		id, spaceID, _, err := invitationBy(ctx, tx, secretDigest, true)
		if err != nil {
			return err
		}
		if _, err = membership(ctx, tx, p.UserID, spaceID); err == nil {
			return cloud.ErrAlreadyMember
		} else if !errors.Is(err, cloud.ErrNotFound) {
			return err
		}
		var members int
		if err = tx.QueryRowContext(ctx, `SELECT count(*) FROM space_memberships WHERE space_id=$1`, spaceID).Scan(&members); err != nil {
			return err
		}
		if members >= l.SpaceMembers {
			return cloud.ErrSpaceFull
		}
		rev, err := w.next(ctx, tx)
		if err != nil {
			return err
		}
		if _, err = tx.ExecContext(ctx, `INSERT INTO space_memberships(space_id,user_id,name,role,revision) SELECT $1,id,coalesce(nullif($3,''),username),'member',$4 FROM users WHERE id=$2`,
			spaceID, p.UserID, strings.TrimSpace(name), rev); err != nil {
			return err
		}
		if _, err = tx.ExecContext(ctx, `DELETE FROM space_tombstones WHERE id=$1 AND user_id=$2`, spaceID, p.UserID); err != nil {
			return err
		}
		if _, err = tx.ExecContext(ctx, `UPDATE space_invitations SET accepted_by=$2,accepted_at=now() WHERE id=$1`, id, p.UserID); err != nil {
			return err
		}
		if err = w.touchSpace(ctx, tx, spaceID, rev); err != nil {
			return err
		}
		list, err := spaceList(ctx, tx, p.UserID, spaceID)
		if err == nil {
			space = list[0]
		}
		return err
	})
	return space, err
}

func (s *Store) Members(ctx context.Context, token []byte, spaceID string) ([]cloud.Member, error) {
	var list []cloud.Member
	err := s.read(ctx, token, func(tx *sql.Tx, p cloud.Principal) error {
		if err := allowed(ctx, tx, p.UserID, spaceID, cloud.ActSeeMembers); err != nil {
			return err
		}
		var err error
		list, err = membersOf(ctx, tx, spaceID)
		return err
	})
	return list, err
}

// RenameMember: cloud.ActRenameSelf for one's own membership, cloud.ActRenameOthers for anyone else's; a
// membership of another space, or none, is ErrNotFound. The same name again changes nothing and takes no revision.
func (s *Store) RenameMember(ctx context.Context, token []byte, spaceID, memberID, name string) error {
	return s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		role, mine, target, err := memberPair(ctx, tx, p.UserID, spaceID, memberID)
		if err != nil {
			return err
		}
		action := cloud.ActRenameOthers
		if target.ID == mine {
			action = cloud.ActRenameSelf
		}
		if !cloud.Can(role, action) {
			return cloud.ErrForbidden
		}
		name = strings.TrimSpace(name)
		if name == target.Name {
			return nil
		}
		if _, err = tx.ExecContext(ctx, `UPDATE space_memberships SET name=$2 WHERE id=$1`, memberID, name); err != nil {
			return err
		}
		return changedSpace(ctx, tx, w, spaceID)
	})
}

// RemoveMember, in one transaction:
//  1. the caller's membership in the space (ErrNotFound without one) and the target's (ErrNotFound when it is not
//     of this space);
//  2. the target is the owner's: ErrForbidden, whoever asks;
//     the target is the caller's own: leaving, cloud.ActLeave;
//     otherwise: removing, cloud.ActRemoveMember (ErrForbidden for a member);
//  3. takes a revision; writes the target account's tombstone of the space, reason "left" or "removed", at the
//     database's now; deletes the membership;
//  4. touches the members that remain and the account that went.
//
// What that account wrote stays in the space.
func (s *Store) RemoveMember(ctx context.Context, token []byte, spaceID, memberID string) error {
	return s.write(ctx, token, func(tx *sql.Tx, p cloud.Principal, w *writing) error {
		role, mine, target, err := memberPair(ctx, tx, p.UserID, spaceID, memberID)
		if err != nil {
			return err
		}
		// The owner's membership is the space: it goes only with the space.
		if !cloud.Can(target.Role, cloud.ActLeave) {
			return cloud.ErrForbidden
		}
		action, reason := cloud.ActRemoveMember, cloud.GoneRemoved
		if target.ID == mine {
			action, reason = cloud.ActLeave, cloud.GoneLeft
		}
		if !cloud.Can(role, action) {
			return cloud.ErrForbidden
		}
		return endMembership(ctx, tx, w, spaceID, target, reason)
	})
}

// endMembership takes a member out of a space: a revision, the tombstone of the space for that account with the
// reason (none when reason is empty: an account that is going), the membership deleted, and everyone touched,
// the one who went included.
func endMembership(ctx context.Context, tx *sql.Tx, w *writing, spaceID string, m cloud.Member, reason string) error {
	rev, err := w.next(ctx, tx)
	if err != nil {
		return err
	}
	if reason != "" {
		if _, err = tx.ExecContext(ctx, `INSERT INTO space_tombstones(id,user_id,deleted_at,reason,owned) VALUES($1,$2,now(),$3,false)
ON CONFLICT (id,user_id) DO UPDATE SET deleted_at=EXCLUDED.deleted_at,reason=EXCLUDED.reason,owned=false`, spaceID, m.UserID, reason); err != nil {
			return err
		}
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM space_memberships WHERE id=$1`, m.ID); err != nil {
		return err
	}
	if err = w.touchSpace(ctx, tx, spaceID, rev); err != nil {
		return err
	}
	return w.touchUser(ctx, tx, m.UserID, rev)
}

// memberPair reads the caller's role and membership in a space (ErrNotFound without one) and the member asked for
// (ErrNotFound when it is not of this space).
func memberPair(ctx context.Context, tx *sql.Tx, userID, spaceID, memberID string) (role, mine string, target cloud.Member, err error) {
	err = tx.QueryRowContext(ctx, `SELECT role,id::text FROM space_memberships WHERE space_id=$1 AND user_id=$2`, spaceID, userID).Scan(&role, &mine)
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrNotFound
	}
	if err != nil {
		return
	}
	err = tx.QueryRowContext(ctx, `SELECT id::text,user_id::text,name,role FROM space_memberships WHERE id=$1 AND space_id=$2`, memberID, spaceID).Scan(&target.ID, &target.UserID, &target.Name, &target.Role)
	if errors.Is(err, sql.ErrNoRows) {
		err = cloud.ErrNotFound
	}
	return
}

// allowed checks that the caller is a member of the space (ErrNotFound otherwise, as for a space that does not
// exist) and that its role permits the action (ErrForbidden otherwise).
func allowed(ctx context.Context, tx *sql.Tx, userID, spaceID string, a cloud.Action) error {
	role, err := membership(ctx, tx, userID, spaceID)
	if err != nil {
		return err
	}
	if !cloud.Can(role, a) {
		return cloud.ErrForbidden
	}
	return nil
}

// membersOf reads the members of a space for a snapshot or a list: owner first, then by created_at, then by ID.
func membersOf(ctx context.Context, tx *sql.Tx, spaceID string) ([]cloud.Member, error) {
	rows, err := tx.QueryContext(ctx, `SELECT m.id::text,m.user_id::text,u.username,m.name,m.role,m.created_at FROM space_memberships m JOIN users u ON u.id=m.user_id
WHERE m.space_id=$1 ORDER BY m.role='owner' DESC,m.created_at,m.id`, spaceID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	list := []cloud.Member{}
	for rows.Next() {
		var m cloud.Member
		if err = rows.Scan(&m.ID, &m.UserID, &m.Username, &m.Name, &m.Role, &m.JoinedAt); err != nil {
			return nil, err
		}
		m.JoinedAt = m.JoinedAt.UTC()
		list = append(list, m)
	}
	return list, rows.Err()
}

// leaveAll is called by DeleteUser (accounts.go) before the account's row goes, because the cascade that follows
// writes no tombstone and wakes nobody:
//   - every space the account owns is deleted as its owner would delete it (deleteSpace: tombstones for every
//     member with reason "deleted", tombstones of its content, members touched);
//   - every other space it is in loses it as if it had left, without a tombstone for an account that is going.
func leaveAll(ctx context.Context, tx *sql.Tx, w *writing, userID string) error {
	rows, err := tx.QueryContext(ctx, `SELECT m.space_id::text,m.id::text,m.role FROM space_memberships m WHERE m.user_id=$1 ORDER BY m.space_id`, userID)
	if err != nil {
		return err
	}
	type in struct{ space, membership, role string }
	var spaces []in
	for rows.Next() {
		var x in
		if err = rows.Scan(&x.space, &x.membership, &x.role); err != nil {
			rows.Close()
			return err
		}
		spaces = append(spaces, x)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return err
	}
	for _, x := range spaces {
		if cloud.Can(x.role, cloud.ActDeleteSpace) {
			err = deleteSpace(ctx, tx, w, x.space, nil)
		} else {
			err = endMembership(ctx, tx, w, x.space, cloud.Member{ID: x.membership, UserID: userID, Role: x.role}, "")
		}
		if err != nil {
			return err
		}
	}
	return nil
}
