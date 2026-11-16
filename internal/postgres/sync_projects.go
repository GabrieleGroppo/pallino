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

func projectAt(ctx context.Context, tx *sql.Tx, user, id string) (*cloud.Project, *cloud.ContentDeletion, bool, error) {
	var owner string
	var p cloud.Project
	err := tx.QueryRowContext(ctx, `SELECT id::text,owner_id::text,space_id::text,name,updated_at,revision FROM projects WHERE id=$1`, id).Scan(&p.ID, &owner, &p.SpaceID, &p.Name, &p.UpdatedAt, &p.Revision)
	if err == nil {
		return &p, nil, owner != user, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return nil, nil, false, err
	}
	var d cloud.ContentDeletion
	err = tx.QueryRowContext(ctx, `SELECT id::text,owner_id::text,deleted_at,revision FROM content_tombstones WHERE kind='project' AND id=$1`, id).Scan(&d.ID, &owner, &d.DeletedAt, &d.Revision)
	if err == nil {
		return nil, &d, owner != user, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return nil, nil, false, err
	}
	return nil, nil, false, nil
}
func resolveProject(ctx context.Context, tx *sql.Tx, user, id string) (string, bool, error) {
	var target, owner string
	err := tx.QueryRowContext(ctx, `SELECT target_id::text,owner_id::text FROM project_aliases WHERE id=$1`, id).Scan(&target, &owner)
	if errors.Is(err, sql.ErrNoRows) {
		return id, false, nil
	}
	return target, owner != user, err
}

// endProject removes a project and leaves its tombstone.
func endProject(ctx context.Context, tx *sql.Tx, user, id string, at time.Time) (*cloud.ContentDeletion, error) {
	n, err := nextRevision(ctx, tx, user)
	if err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `DELETE FROM projects WHERE id=$1`, id); err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `INSERT INTO content_tombstones(kind,id,owner_id,deleted_at,revision) VALUES('project',$1,$2,$3,$4)`, id, user, at, n); err != nil {
		return nil, err
	}
	return &cloud.ContentDeletion{ID: id, DeletedAt: at, Revision: n}, nil
}

// joinProject ends project id in favour of target, and what named id now names target. Target takes a new revision:
// the sender's base may be ahead of target's, and it ignores what is older than its base.
func joinProject(ctx context.Context, tx *sql.Tx, user, id, target string, at time.Time) (*cloud.Project, error) {
	if _, err := endProject(ctx, tx, user, id, at); err != nil {
		return nil, err
	}
	if _, err := tx.ExecContext(ctx, `UPDATE project_aliases SET target_id=$2 WHERE target_id=$1`, id, target); err != nil {
		return nil, err
	}
	if _, err := tx.ExecContext(ctx, `INSERT INTO project_aliases(id,owner_id,target_id) VALUES($1,$2,$3)`, id, user, target); err != nil {
		return nil, err
	}
	n, err := nextRevision(ctx, tx, user)
	if err != nil {
		return nil, err
	}
	if _, err = tx.ExecContext(ctx, `UPDATE projects SET revision=$2 WHERE id=$1`, target, n); err != nil {
		return nil, err
	}
	joined, _, _, err := projectAt(ctx, tx, user, target)
	return joined, err
}

// What makes a record unusable on its own. It gets an outcome and the others go on.
func projectFault(p cloud.ProjectState) string {
	switch {
	case !validName(p.Name):
		return "name"
	case p.UpdatedAt.IsZero():
		return "updated_at"
	case p.BaseRevision < 0:
		return "base_revision"
	}
	return ""
}
func deletionFault(d cloud.ProjectDeletion) string {
	switch {
	case d.DeletedAt.IsZero():
		return "deleted_at"
	case d.BaseRevision < 0:
		return "base_revision"
	}
	return ""
}
