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
// migration the code relies on, so a database that is behind fails here and not at the first request. Each phase
// adds the columns of its migration (sync_counter, space_invitations, notes, note_versions, tasks, blobs).
func (s *Store) Ready(ctx context.Context) error {
	rows, err := s.DB.QueryContext(ctx, `SELECT u.username,u.revision,u.sync_epoch,s.version,m.role,a.refresh_expires_at,r.created_at,p.revision FROM users u CROSS JOIN spaces s CROSS JOIN space_memberships m CROSS JOIN auth_sessions a CROSS JOIN refresh_tokens r CROSS JOIN projects p LIMIT 0`)
	if err != nil {
		return err
	}
	return rows.Close()
}

type scanner interface{ Scan(...any) error }
