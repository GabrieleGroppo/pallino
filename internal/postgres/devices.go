package postgres

import (
	"context"
	"sort"
)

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
