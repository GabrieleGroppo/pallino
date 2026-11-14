package postgres

import (
	"context"
	"database/sql"
	"errors"
	"sort"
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
func nextRevision(ctx context.Context, tx *sql.Tx, user string) (int64, error) {
	var n int64
	err := tx.QueryRowContext(ctx, `UPDATE users SET revision=revision+1 WHERE id=$1 RETURNING revision`, user).Scan(&n)
	return n, err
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

// rejectedBy adds the space IDs a merge refused, each once.
func rejectedBy(all []string, result any) []string {
	r, _ := result.(cloud.SyncResult)
	for _, id := range r.Rejected {
		found := false
		for _, known := range all {
			found = found || known == id
		}
		if !found {
			all = append(all, id)
		}
	}
	return all
}

func syncContent(ctx context.Context, tx *sql.Tx, user string, c cloud.Command) (any, bool, error) {
	var head int64
	var epoch string
	var now time.Time
	if err := tx.QueryRowContext(ctx, `SELECT revision,sync_epoch::text,clock_timestamp() FROM users WHERE id=$1`, user).Scan(&head, &epoch, &now); err != nil {
		return nil, false, err
	}
	if c.Since < 0 {
		return nil, false, cloud.ErrInvalid
	}
	// A cursor or a base past the head was issued by another history of this account, as is another epoch: the
	// client starts again instead of failing at every round, or skipping revisions issued twice.
	ahead := (c.Epoch != "" && c.Epoch != epoch) || c.Since > head
	for _, p := range c.Projects {
		ahead = ahead || p.BaseRevision > head
	}
	for _, d := range c.ProjectDeleted {
		ahead = ahead || d.BaseRevision > head
	}
	if ahead {
		return nil, false, cloud.ResetRequired{Epoch: epoch}
	}
	clamp := func(t time.Time) time.Time {
		if t.After(now) {
			return now
		}
		return t.UTC().Truncate(time.Microsecond)
	}
	start := head
	rejected := []string{}
	if c.SyncSpaces {
		merged, wrote, err := syncSpaces(ctx, tx, user, cloud.Command{Spaces: c.Spaces})
		if err != nil {
			return nil, false, err
		}
		rejected = rejectedBy(rejected, merged)
		if wrote {
			if _, err = nextRevision(ctx, tx, user); err != nil {
				return nil, false, err
			}
		}
	}
	out := cloud.SyncDelta{Epoch: epoch, Projects: []cloud.Project{}, Deleted: []cloud.ContentDeletion{}, Outcomes: []cloud.SyncOutcome{}}
	// Deletions first: one that frees a name lets a project in this same request take it.
	for _, v := range c.ProjectDeleted {
		if fault := deletionFault(v); fault != "" {
			out.Outcomes = append(out.Outcomes, cloud.SyncOutcome{ID: v.ID, Code: "invalid", Reason: fault})
			continue
		}
		id, foreign, err := resolveProject(ctx, tx, user, v.ID)
		if err != nil {
			return nil, false, err
		}
		p, d, foreignRecord, err := projectAt(ctx, tx, user, id)
		if err != nil {
			return nil, false, err
		}
		outcome := cloud.SyncOutcome{ID: v.ID, Code: "settled", Project: p, Deleted: d}
		if foreign || foreignRecord {
			outcome.Code = "foreign_id"
			outcome.Project = nil
			outcome.Deleted = nil
		} else if p != nil && (v.BaseRevision == p.Revision || (!v.DeletedAt.After(now) && clamp(v.DeletedAt).After(p.UpdatedAt))) {
			gone, err := endProject(ctx, tx, user, id, clamp(v.DeletedAt))
			if err != nil {
				return nil, false, err
			}
			outcome.Project = nil
			outcome.Deleted = gone
		}
		out.Outcomes = append(out.Outcomes, outcome)
	}
	// A project moved out of a space this request deletes has to leave it, or the deletion takes it along.
	deleting := map[string]bool{}
	if c.SyncSpaces {
		for _, d := range c.Deleted {
			deleting[d.ID] = true
		}
	}
	for _, v := range c.Projects {
		if fault := projectFault(v); fault != "" {
			out.Outcomes = append(out.Outcomes, cloud.SyncOutcome{ID: v.ID, Code: "invalid", Reason: fault})
			continue
		}
		id, foreign, err := resolveProject(ctx, tx, user, v.ID)
		if err != nil {
			return nil, false, err
		}
		p, d, foreignRecord, err := projectAt(ctx, tx, user, id)
		if err != nil {
			return nil, false, err
		}
		outcome := cloud.SyncOutcome{ID: v.ID, Code: "settled", Project: p, Deleted: d}
		if foreign || foreignRecord {
			outcome.Code = "foreign_id"
			outcome.Project = nil
			outcome.Deleted = nil
			out.Outcomes = append(out.Outcomes, outcome)
			continue
		}
		kind, _, _, err := spaceKindOf(ctx, tx, user, v.SpaceID)
		if err != nil {
			return nil, false, err
		}
		if kind != liveSpace {
			outcome.Code = "invalid_space"
			out.Outcomes = append(out.Outcomes, outcome)
			continue
		}
		at := clamp(v.UpdatedAt)
		rev := int64(0)
		var current time.Time
		if p != nil {
			rev = p.Revision
			current = p.UpdatedAt
		}
		if d != nil {
			rev = d.Revision
			current = d.DeletedAt
		}
		// An alias is a settled identity, never a second creation overwriting its target.
		win := id == v.ID && (v.BaseRevision == rev || (!v.UpdatedAt.After(now) && at.After(current)))
		name := strings.TrimSpace(v.Name)
		leaving := id == v.ID && p != nil && p.SpaceID != v.SpaceID && deleting[p.SpaceID]
		if leaving && !win {
			// The edit lost, the move doesn't: it goes as it is now.
			name, at = p.Name, current
		}
		same := p != nil && p.SpaceID == v.SpaceID && p.Name == name
		if (win || leaving) && !same {
			var duplicate string
			err = tx.QueryRowContext(ctx, `SELECT id::text FROM projects WHERE owner_id=$1 AND space_id=$2 AND name_key=$3 AND id<>$4`, user, v.SpaceID, projectKey(name), id).Scan(&duplicate)
			if err == nil {
				switch {
				case p == nil && d == nil:
					if _, err = tx.ExecContext(ctx, `INSERT INTO project_aliases(id,owner_id,target_id) VALUES($1,$2,$3)`, v.ID, user, duplicate); err != nil {
						return nil, false, err
					}
					outcome.Project, outcome.Deleted, _, err = projectAt(ctx, tx, user, duplicate)
					outcome.Code = "joined"
				case leaving:
					outcome.Project, err = joinProject(ctx, tx, user, id, duplicate, at)
					outcome.Deleted = nil
					outcome.Code = "joined"
				default:
					outcome.Code = "name_taken"
				}
				if err != nil {
					return nil, false, err
				}
			} else if !errors.Is(err, sql.ErrNoRows) {
				return nil, false, err
			} else {
				n, err := nextRevision(ctx, tx, user)
				if err != nil {
					return nil, false, err
				}
				if _, err = tx.ExecContext(ctx, `DELETE FROM content_tombstones WHERE kind='project' AND id=$1`, id); err != nil {
					return nil, false, err
				}
				if _, err = tx.ExecContext(ctx, `INSERT INTO projects(id,owner_id,space_id,name,name_key,updated_at,revision) VALUES($1,$2,$3,$4,$5,$6,$7) ON CONFLICT(id) DO UPDATE SET space_id=EXCLUDED.space_id,name=EXCLUDED.name,name_key=EXCLUDED.name_key,updated_at=EXCLUDED.updated_at,revision=EXCLUDED.revision`, id, user, v.SpaceID, name, projectKey(name), at, n); err != nil {
					return nil, false, err
				}
				outcome.Project = &cloud.Project{ID: id, SpaceID: v.SpaceID, Name: name, UpdatedAt: at, Revision: n}
				outcome.Deleted = nil
			}
		}
		out.Outcomes = append(out.Outcomes, outcome)
	}
	if c.SyncSpaces {
		merged, wrote, err := syncSpaces(ctx, tx, user, cloud.Command{Deleted: c.Deleted})
		if err != nil {
			return nil, false, err
		}
		rejected = rejectedBy(rejected, merged)
		if wrote {
			if _, err = nextRevision(ctx, tx, user); err != nil {
				return nil, false, err
			}
		}
	}
	if err := tx.QueryRowContext(ctx, `SELECT revision FROM users WHERE id=$1`, user).Scan(&out.Revision); err != nil {
		return nil, false, err
	}
	// Read both collections from the same transaction. Acknowledgements don't move the pull cursor.
	rows, err := tx.QueryContext(ctx, `SELECT id::text,space_id::text,name,updated_at,revision,false FROM projects WHERE owner_id=$1 AND revision>$2 UNION ALL SELECT id::text,'','',deleted_at,revision,true FROM content_tombstones WHERE owner_id=$1 AND revision>$2 ORDER BY 5 LIMIT 501`, user, c.Since)
	if err != nil {
		return nil, false, err
	}
	type change struct {
		p       cloud.Project
		deleted bool
	}
	var changes []change
	for rows.Next() {
		var x change
		if err = rows.Scan(&x.p.ID, &x.p.SpaceID, &x.p.Name, &x.p.UpdatedAt, &x.p.Revision, &x.deleted); err != nil {
			rows.Close()
			return nil, false, err
		}
		changes = append(changes, x)
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return nil, false, err
	}
	out.More = len(changes) > 500
	if out.More {
		changes = changes[:500]
	}
	out.NextSince = out.Revision
	for _, x := range changes {
		if x.deleted {
			out.Deleted = append(out.Deleted, cloud.ContentDeletion{ID: x.p.ID, DeletedAt: x.p.UpdatedAt, Revision: x.p.Revision})
		} else {
			out.Projects = append(out.Projects, x.p)
		}
	}
	if out.More {
		out.NextSince = changes[len(changes)-1].p.Revision
	}
	out.Spaces.Spaces, err = spaceList(ctx, tx, user, "")
	if err != nil {
		return nil, false, err
	}
	out.Spaces.Deleted, err = tombstones(ctx, tx, user)
	if err != nil {
		return nil, false, err
	}
	out.Spaces.Rejected = rejected
	out.Spaces.Revision = out.Revision
	// Later operations in this same batch may have deleted an acknowledged project.
	for i := range out.Outcomes {
		o := &out.Outcomes[i]
		if o.Project != nil {
			o.Project, o.Deleted, _, err = projectAt(ctx, tx, user, o.Project.ID)
			if err != nil {
				return nil, false, err
			}
		}
	}
	return out, out.Revision != start, nil
}

// PendingPushes returns one current revision per active registered device.
func (s *Store) PushDevices(ctx context.Context) ([]PushDevice, error) {
	rows, err := s.DB.QueryContext(ctx, `SELECT d.token,u.id::text,u.revision FROM push_devices d JOIN auth_sessions a ON a.id=d.session_id JOIN users u ON u.id=a.user_id WHERE a.refresh_expires_at>now()`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []PushDevice
	for rows.Next() {
		var d PushDevice
		if err = rows.Scan(&d.Token, &d.UserID, &d.Revision); err != nil {
			return nil, err
		}
		out = append(out, d)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Token < out[j].Token })
	return out, rows.Err()
}

type PushDevice struct {
	Token, UserID string
	Revision      int64
}

func (s *Store) RemovePushDevice(ctx context.Context, token string) error {
	_, err := s.DB.ExecContext(ctx, `DELETE FROM push_devices WHERE token=$1`, token)
	return err
}
