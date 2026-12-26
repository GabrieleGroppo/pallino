package postgres

import (
	"context"
	"database/sql"
	"errors"
	"strings"
	"time"
	"unicode"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// Projects in a synchronization (docs/API.md, "Progetti"). A project is typed: the server reads its name, because
// it joins the projects of a space that have the same one.

func projectKey(name string) string {
	lower := strings.ToLower(strings.TrimSpace(name))
	var b strings.Builder
	for _, r := range lower {
		if unicode.IsLetter(r) || unicode.IsDigit(r) {
			b.WriteRune(r)
		}
	}
	if b.Len() == 0 {
		return "symbols:" + lower
	}
	return b.String()
}

// tombstoneSeen is the condition under which the account $1 can see tombstone t: it is in a space the account
// is a member of, or in a space that was deleted while the account was in it; or it is one of the account's own
// from before migration 009, which know no space. It is what the pull delivers.
const tombstoneSeen = `(CASE WHEN t.space_id IS NULL THEN t.legacy_user_id=$1 ELSE
 EXISTS(SELECT 1 FROM space_memberships sm WHERE sm.space_id=t.space_id AND sm.user_id=$1)
 OR EXISTS(SELECT 1 FROM space_tombstones st WHERE st.id=t.space_id AND st.user_id=$1 AND st.reason='deleted') END)`

// tombstoneHeld is the narrower condition under which tombstone t keeps an ID the account $1 may write: it is in a
// space the account is in now, or one of its own from before 009. An ID known only from a space that is gone, or
// that the account left, is somebody else's (docs/API.md, "ID e space").
const tombstoneHeld = `(CASE WHEN t.space_id IS NULL THEN t.legacy_user_id=$1 ELSE
 EXISTS(SELECT 1 FROM space_memberships sm WHERE sm.space_id=t.space_id AND sm.user_id=$1) END)`

// projectAt says what the server knows about a project ID, for user: the project alive, or its tombstone, and
// hidden when the ID is alive in a space the user is not in, or known only by tombstones that do not count. strict
// is for a write, as in noteAt: only the tombstones of spaces the user is in now count.
func projectAt(ctx context.Context, tx *sql.Tx, user, id string, strict bool) (p *cloud.Project, gone *cloud.ContentDeletion, hidden bool, err error) {
	var v cloud.Project
	var member bool
	err = tx.QueryRowContext(ctx, `SELECT p.id::text,p.space_id::text,p.name,p.icon,p.updated_at,p.revision,EXISTS(SELECT 1 FROM space_memberships m WHERE m.space_id=p.space_id AND m.user_id=$1) FROM projects p WHERE p.id=$2`, user, id).Scan(&v.ID, &v.SpaceID, &v.Name, &v.Icon, &v.UpdatedAt, &v.Revision, &member)
	if err == nil {
		if !member {
			return nil, nil, true, nil
		}
		v.UpdatedAt = v.UpdatedAt.UTC()
		return &v, nil, false, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return nil, nil, false, err
	}
	gone, hidden, err = tombstoneAt(ctx, tx, cloud.KindProject, user, id, strict)
	return nil, gone, hidden, err
}

// resolveProject follows an alias: the ID of a project that joined another names that other one. Who may see it
// is decided by where the project it names is.
func resolveProject(ctx context.Context, tx *sql.Tx, id string) (string, error) {
	var target string
	err := tx.QueryRowContext(ctx, `SELECT target_id::text FROM project_aliases WHERE id=$1`, id).Scan(&target)
	if errors.Is(err, sql.ErrNoRows) {
		return id, nil
	}
	return target, err
}

// writeProject applies one project of a request and returns its outcome:
//
//  1. projectFault → "invalid";
//  2. an ID (or the project an alias names) the caller can't see → "foreign_id";
//  3. a space the caller is not in → "invalid_space";
//  4. cloud.Decide on the project, or on its tombstone: a lost write, an alias, or the same name and icon in the
//     same space change nothing and answer the project as it is. A write without an icon (an earlier client) keeps
//     the one the project has;
//  5. the name taken by another project of the space: a creation joins it ("joined", and its ID becomes an alias
//     of that one), a rename is refused ("name_taken");
//  6. otherwise one revision, saved, and the spaces it is in and left touched.
//
// A project moved out of a space the same request deletes leaves it even when its edit lost, as it is now: the
// deletion must not take it along.
func writeProject(ctx context.Context, tx *sql.Tx, st *syncState, v cloud.ProjectState) (cloud.SyncOutcome, error) {
	outcome := cloud.SyncOutcome{Kind: cloud.KindProject, ID: v.ID, Code: cloud.OutcomeSettled}
	if fault := projectFault(v); fault != "" {
		outcome.Code, outcome.Reason = cloud.OutcomeInvalid, fault
		return outcome, nil
	}
	id, err := resolveProject(ctx, tx, v.ID)
	if err != nil {
		return outcome, err
	}
	p, d, hidden, err := projectAt(ctx, tx, st.user, id, true)
	if err != nil {
		return outcome, err
	}
	if hidden {
		outcome.Code = cloud.OutcomeForeignID
		return outcome, nil
	}
	kind, role, _, err := spaceKindOf(ctx, tx, st.user, v.SpaceID)
	if err != nil {
		return outcome, err
	}
	if kind != liveSpace || !cloud.Can(role, cloud.ActContent) {
		outcome.Code = cloud.OutcomeInvalidSpace
		return outcome, nil
	}
	outcome.Project, outcome.Deleted = p, d
	if id != v.ID {
		// An alias: the client's project joined this one, and every new send says so again.
		outcome.Code = cloud.OutcomeJoined
	}
	var stored cloud.Stored
	if p != nil {
		stored = cloud.Stored{Revision: p.Revision, At: p.UpdatedAt}
	}
	if d != nil {
		stored = cloud.Stored{Revision: d.Revision, At: d.DeletedAt}
	}
	accept, at := cloud.Decide(v.BaseRevision, v.UpdatedAt, stored, st.now)
	// An alias is a settled identity, never a second creation overwriting its target.
	win := id == v.ID && accept
	name, icon := strings.TrimSpace(v.Name), v.Icon
	if icon == nil && p != nil {
		icon = p.Icon
	}
	leaving := id == v.ID && p != nil && p.SpaceID != v.SpaceID && st.deletingSpaces[p.SpaceID]
	if leaving && !win {
		// The edit lost, the move doesn't: it goes as it is now.
		name, icon, at = p.Name, p.Icon, p.UpdatedAt
	}
	same := p != nil && p.SpaceID == v.SpaceID && p.Name == name && cloud.SameIcon(p.Icon, icon)
	if !(win || leaving) || same {
		return outcome, nil
	}
	var duplicate string
	err = tx.QueryRowContext(ctx, `SELECT id::text FROM projects WHERE space_id=$1 AND name_key=$2 AND id<>$3`, v.SpaceID, projectKey(name), id).Scan(&duplicate)
	switch {
	case err == nil && p == nil && d == nil:
		if _, err = tx.ExecContext(ctx, `INSERT INTO project_aliases(id,target_id) VALUES($1,$2)`, v.ID, duplicate); err != nil {
			return outcome, err
		}
		outcome.Code = cloud.OutcomeJoined
		outcome.Project, outcome.Deleted, _, err = projectAt(ctx, tx, st.user, duplicate, false)
		return outcome, err
	case err == nil && leaving:
		outcome.Code, outcome.Deleted = cloud.OutcomeJoined, nil
		outcome.Project, err = joinProject(ctx, tx, st, id, duplicate, at)
		return outcome, err
	case err == nil:
		outcome.Code = cloud.OutcomeNameTaken
		return outcome, nil
	case !errors.Is(err, sql.ErrNoRows):
		return outcome, err
	}
	n, err := st.w.next(ctx, tx)
	if err != nil {
		return outcome, err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind='project' AND id=$1 AND (space_id=$2 OR space_id IS NULL)`, id, v.SpaceID); err != nil {
		return outcome, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO projects(id,created_by,space_id,name,name_key,icon,updated_at,revision) VALUES($1,$2,$3,$4,$5,$6,$7,$8) ON CONFLICT(id) DO UPDATE SET space_id=EXCLUDED.space_id,name=EXCLUDED.name,name_key=EXCLUDED.name_key,icon=EXCLUDED.icon,updated_at=EXCLUDED.updated_at,revision=EXCLUDED.revision`, id, st.user, v.SpaceID, name, projectKey(name), icon, at, n); err != nil {
		return outcome, err
	}
	if err = st.touch(ctx, tx, v.SpaceID, n); err != nil {
		return outcome, err
	}
	if p != nil && p.SpaceID != v.SpaceID {
		if err = st.touch(ctx, tx, p.SpaceID, n); err != nil {
			return outcome, err
		}
		// Its notes go with it.
		if err = moveProject(ctx, tx, st, id, v.SpaceID, n); err != nil {
			return outcome, err
		}
	}
	outcome.Project = &cloud.Project{ID: id, SpaceID: v.SpaceID, Name: name, Icon: icon, UpdatedAt: at, Revision: n}
	outcome.Deleted = nil
	return outcome, nil
}

// deleteProject applies one deletion of a project. An alias deletes the project it names, which the client
// joined its own to. cloud.Decide against the live project: accepted, it goes and leaves its tombstone; lost, the
// outcome carries the project. One already deleted answers its tombstone; one never seen answers nothing.
func deleteProject(ctx context.Context, tx *sql.Tx, st *syncState, v cloud.Deletion) (cloud.SyncOutcome, error) {
	outcome := cloud.SyncOutcome{Kind: cloud.KindProject, ID: v.ID, Code: cloud.OutcomeSettled}
	if fault := deletionFault(v); fault != "" {
		outcome.Code, outcome.Reason = cloud.OutcomeInvalid, fault
		return outcome, nil
	}
	id, err := resolveProject(ctx, tx, v.ID)
	if err != nil {
		return outcome, err
	}
	p, d, hidden, err := projectAt(ctx, tx, st.user, id, true)
	if err != nil {
		return outcome, err
	}
	if hidden {
		outcome.Code = cloud.OutcomeForeignID
		return outcome, nil
	}
	outcome.Project, outcome.Deleted = p, d
	if p == nil {
		return outcome, nil
	}
	if accept, at := cloud.Decide(v.BaseRevision, v.DeletedAt, cloud.Stored{Revision: p.Revision, At: p.UpdatedAt}, st.now); accept {
		outcome.Project = nil
		outcome.Deleted, err = endProject(ctx, tx, st, id, at)
	}
	return outcome, err
}

// endProject removes a project and leaves its tombstone in the space it was in.
func endProject(ctx context.Context, tx *sql.Tx, st *syncState, id string, at time.Time) (*cloud.ContentDeletion, error) {
	n, err := st.w.next(ctx, tx)
	if err != nil {
		return nil, err
	}
	var space string
	if err = tx.QueryRowContext(ctx, `DELETE FROM projects WHERE id=$1 RETURNING space_id::text`, id).Scan(&space); err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,space_id,deleted_at,revision) VALUES('project',$1,$2,$3,$4)
ON CONFLICT (kind,id,space_id) WHERE space_id IS NOT NULL DO UPDATE SET deleted_at=EXCLUDED.deleted_at,revision=EXCLUDED.revision`, id, space, at, n); err != nil {
		return nil, err
	}
	if err = st.touch(ctx, tx, space, n); err != nil {
		return nil, err
	}
	return &cloud.ContentDeletion{Kind: cloud.KindProject, ID: id, SpaceID: space, DeletedAt: at, Revision: n}, nil
}

// joinProject ends project id in favour of target, and what named id now names target. Target takes a new revision:
// the sender's base may be ahead of target's, and it ignores what is older than its base.
func joinProject(ctx context.Context, tx *sql.Tx, st *syncState, id, target string, at time.Time) (*cloud.Project, error) {
	if _, err := endProject(ctx, tx, st, id, at); err != nil {
		return nil, err
	}
	if _, err := tx.ExecContext(ctx, `UPDATE project_aliases SET target_id=$2 WHERE target_id=$1`, id, target); err != nil {
		return nil, err
	}
	if _, err := tx.ExecContext(ctx, `INSERT INTO project_aliases(id,target_id) VALUES($1,$2)`, id, target); err != nil {
		return nil, err
	}
	n, err := st.w.next(ctx, tx)
	if err != nil {
		return nil, err
	}
	var space string
	if err = tx.QueryRowContext(ctx, `UPDATE projects SET revision=$2 WHERE id=$1 RETURNING space_id::text`, target, n).Scan(&space); err != nil {
		return nil, err
	}
	if err = st.touch(ctx, tx, space, n); err != nil {
		return nil, err
	}
	joined, _, _, err := projectAt(ctx, tx, st.user, target, false)
	return joined, err
}

// What makes a record unusable on its own. It gets an outcome and the others go on.
func projectFault(p cloud.ProjectState) string {
	switch {
	case !validName(p.Name):
		return "name"
	case p.Icon != nil && !cloud.ValidIcon(*p.Icon):
		return "icon"
	case p.UpdatedAt.IsZero():
		return "updated_at"
	case p.BaseRevision < 0:
		return "base_revision"
	}
	return ""
}
func deletionFault(d cloud.Deletion) string {
	switch {
	case d.DeletedAt.IsZero():
		return "deleted_at"
	case d.BaseRevision < 0:
		return "base_revision"
	}
	return ""
}
