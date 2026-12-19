package friend

import (
	"context"
	"fmt"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
	"github.com/jackc/pgx/v5/pgxpool"
)

type PostgresFriendRepository struct {
	db *pgxpool.Pool
}

func NewPostgresFriendRepository(db *pgxpool.Pool) *PostgresFriendRepository {
	return &PostgresFriendRepository{db: db}
}

// GetFriendsByUserId returns the user's friends and pending requests, each sorted by name.
func (r *PostgresFriendRepository) GetFriendsByUserId(ctx context.Context, userId uint32) (Friends, error) {
	query := `
		SELECT u.user_id, u.username, u.first_name, u.last_name, f.accepted_at IS NOT NULL, f.requester_id = $1
		FROM friendships AS f
		JOIN users AS u ON u.user_id = CASE WHEN f.requester_id = $1 THEN f.addressee_id ELSE f.requester_id END
		WHERE f.requester_id = $1 OR f.addressee_id = $1
		ORDER BY lower(u.first_name), lower(u.last_name), u.user_id
	`
	rows, err := r.db.Query(ctx, query, userId)
	if err != nil {
		return Friends{}, fmt.Errorf("Get friends failed: %w", err)
	}
	defer rows.Close()

	var friends Friends
	for rows.Next() {
		var other user.User
		var accepted, sentByUser bool
		if err := rows.Scan(&other.UserId, &other.UserName, &other.FirstName, &other.LastName, &accepted, &sentByUser); err != nil {
			return Friends{}, fmt.Errorf("Scan friend failed: %w", err)
		}
		switch {
		case accepted:
			friends.Friends = append(friends.Friends, other)
		case sentByUser:
			friends.SentRequests = append(friends.SentRequests, other)
		default:
			friends.IncomingRequests = append(friends.IncomingRequests, other)
		}
	}
	if err := rows.Err(); err != nil {
		return Friends{}, fmt.Errorf("Rows iteration failed: %w", err)
	}

	return friends, nil
}

// SendRequest stores a friend request from userId to otherId, or accepts the one otherId has already
// sent. Nothing changes if userId has already sent one or the two are friends.
func (r *PostgresFriendRepository) SendRequest(ctx context.Context, userId uint32, otherId uint32) error {
	query := `
		INSERT INTO friendships (requester_id, addressee_id)
		VALUES ($1, $2)
		ON CONFLICT (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id))
		DO UPDATE SET accepted_at = CURRENT_TIMESTAMP
		WHERE friendships.requester_id = EXCLUDED.addressee_id AND friendships.accepted_at IS NULL
	`
	if _, err := r.db.Exec(ctx, query, userId, otherId); err != nil {
		return fmt.Errorf("Send friend request failed: %w", err)
	}
	return nil
}

// AcceptRequest accepts the friend request otherId has sent userId. Nothing changes if the two are
// already friends. Without a request from otherId it is ErrRequestNotFound.
func (r *PostgresFriendRepository) AcceptRequest(ctx context.Context, userId uint32, otherId uint32) error {
	query := `
		UPDATE friendships
		SET accepted_at = COALESCE(accepted_at, CURRENT_TIMESTAMP)
		WHERE (requester_id = $2 AND addressee_id = $1)
			OR (requester_id = $1 AND addressee_id = $2 AND accepted_at IS NOT NULL)
	`
	tag, err := r.db.Exec(ctx, query, userId, otherId)
	if err != nil {
		return fmt.Errorf("Accept friend request failed: %w", err)
	}
	if tag.RowsAffected() == 0 {
		return ErrRequestNotFound
	}
	return nil
}

// RemoveFriend deletes the friendship or pending request between the two users, if there is one.
func (r *PostgresFriendRepository) RemoveFriend(ctx context.Context, userId uint32, otherId uint32) error {
	query := `
		DELETE FROM friendships
		WHERE (requester_id = $1 AND addressee_id = $2) OR (requester_id = $2 AND addressee_id = $1)
	`
	if _, err := r.db.Exec(ctx, query, userId, otherId); err != nil {
		return fmt.Errorf("Remove friend failed: %w", err)
	}
	return nil
}

// AreFriends reports whether the two users are friends. A pending request doesn't count.
func (r *PostgresFriendRepository) AreFriends(ctx context.Context, userId uint32, otherId uint32) (bool, error) {
	query := `
		SELECT EXISTS (
			SELECT 1
			FROM friendships
			WHERE ((requester_id = $1 AND addressee_id = $2) OR (requester_id = $2 AND addressee_id = $1))
				AND accepted_at IS NOT NULL
		)
	`
	var friends bool
	if err := r.db.QueryRow(ctx, query, userId, otherId).Scan(&friends); err != nil {
		return false, fmt.Errorf("Get friendship failed: %w", err)
	}
	return friends, nil
}
