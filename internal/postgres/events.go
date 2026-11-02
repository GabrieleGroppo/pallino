package postgres

import (
	"context"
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
func (s *Store) signal() {
	s.changeMu.Lock()
	defer s.changeMu.Unlock()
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
				if err == nil && n.Payload == schema {
					s.signal()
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
