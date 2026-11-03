package postgres

import (
	"context"
	"encoding/json"
	"log/slog"
	"time"

	"github.com/jackc/pgx/v5"
)

func (s *Store) Changes() <-chan struct{} {
	s.changeMu.Lock()
	defer s.changeMu.Unlock()
	if s.changed == nil {
		s.changed = make(chan struct{})
	}
	return s.changed
}
func (s *Store) ChangesFor(user string) <-chan struct{} {
	s.changeMu.Lock()
	defer s.changeMu.Unlock()
	if s.userChanges == nil {
		s.userChanges = map[string]chan struct{}{}
	}
	if s.userChanges[user] == nil {
		s.userChanges[user] = make(chan struct{})
	}
	return s.userChanges[user]
}
func (s *Store) signalUser(user string) {
	s.changeMu.Lock()
	defer s.changeMu.Unlock()
	if s.changed != nil {
		close(s.changed)
	}
	s.changed = make(chan struct{})
	if ch := s.userChanges[user]; ch != nil {
		close(ch)
		delete(s.userChanges, user)
	}
}
func (s *Store) signal() {
	s.changeMu.Lock()
	defer s.changeMu.Unlock()
	for id, ch := range s.userChanges {
		close(ch)
		delete(s.userChanges, id)
	}
	if s.changed != nil {
		close(s.changed)
	}
	s.changed = make(chan struct{})
}

// Listen reconnects independently of requests. SSE periodically reloads the
// snapshot as well, so missed notifications cannot lose state.
func (s *Store) Listen(ctx context.Context, dsn string, logger *slog.Logger) {
	for ctx.Err() == nil {
		connectCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
		conn, err := pgx.Connect(connectCtx, dsn)
		cancel()
		if err == nil {
			setupCtx, stop := context.WithTimeout(ctx, 10*time.Second)
			var schema string
			err = conn.QueryRow(setupCtx, `SELECT current_schema()`).Scan(&schema)
			if err == nil {
				_, err = conn.Exec(setupCtx, `LISTEN pallino_changes`)
			}
			stop()
			if err == nil {
				s.signal()
			}
			for err == nil {
				n, waitErr := conn.WaitForNotification(ctx)
				err = waitErr
				if err == nil {
					if n.Payload == schema {
						s.signal()
					} else {
						var p struct {
							Schema string `json:"schema"`
							User   string `json:"user"`
						}
						if json.Unmarshal([]byte(n.Payload), &p) == nil && p.Schema == schema && p.User != "" {
							s.signalUser(p.User)
						}
					}
				}
			}
			closeCtx, done := context.WithTimeout(context.Background(), 2*time.Second)
			_ = conn.Close(closeCtx)
			done()
		}
		if ctx.Err() != nil {
			return
		}
		logger.Warn("database event listener reconnecting")
		timer := time.NewTimer(2 * time.Second)
		select {
		case <-ctx.Done():
			timer.Stop()
			return
		case <-timer.C:
		}
	}
}
