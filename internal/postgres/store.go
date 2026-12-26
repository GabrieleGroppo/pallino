// Package postgres implements account persistence using explicit SQL and pgx.
package postgres

import (
	"context"
	"database/sql"
	"errors"
	"sync"
	"time"

	_ "github.com/jackc/pgx/v5/stdlib"
)

type Store struct {
	DB          *sql.DB
	changeMu    sync.Mutex
	changed     chan struct{}
	userChanges map[string]chan struct{}
}

func Open(ctx context.Context, url string) (*Store, error) {
	db, err := sql.Open("pgx", url)
	if err != nil {
		return nil, errors.New("invalid PostgreSQL configuration")
	}
	db.SetMaxOpenConns(10)
	db.SetMaxIdleConns(5)
	db.SetConnMaxLifetime(30 * time.Minute)
	if err := db.PingContext(ctx); err != nil {
		db.Close()
		return nil, errors.New("cannot connect to PostgreSQL")
	}
	return &Store{DB: db}, nil
}

// Ready reports whether the schema this build needs is there: it names a column of every table and of every
// migration the code relies on, so a database that is behind fails here and not at the first request.
func (s *Store) Ready(ctx context.Context) error {
	rows, err := s.DB.QueryContext(ctx, `SELECT u.username,u.revision,u.sync_epoch,s.version,m.role,m.revision,m.look_palette,a.access_used,r.previous,p.revision,p.created_by,p.icon,c.revision,t.space_id,st.reason,st.owned,i.accepted_at,n.text_accepted_at,v.reason,k.parent_id,b.mime,rb.sha256,ak.last_used_at,kg.actions,pr.expires_at FROM users u CROSS JOIN spaces s CROSS JOIN space_memberships m CROSS JOIN auth_sessions a CROSS JOIN refresh_tokens r CROSS JOIN projects p CROSS JOIN sync_counter c CROSS JOIN content_tombstones t CROSS JOIN space_tombstones st CROSS JOIN space_invitations i CROSS JOIN notes n CROSS JOIN note_versions v CROSS JOIN tasks k CROSS JOIN blobs b CROSS JOIN released_blobs rb CROSS JOIN api_keys ak CROSS JOIN api_key_grants kg CROSS JOIN password_resets pr LIMIT 0`)
	if err != nil {
		return err
	}
	return rows.Close()
}

type scanner interface{ Scan(...any) error }
