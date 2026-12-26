// Package listing has what the lists of things users have logged have in common.
package listing

import (
	"context"
	"errors"
	"net/http"
	"strconv"
	"time"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/user"
)

var ErrNotFriends = errors.New("users are not friends")

// A Filter narrows a list of things users have logged, sorted newest first.
type Filter struct {
	// UserIds is whose things to list.
	UserIds []uint32
	// Until leaves out things from after it, if set.
	Until *time.Time
	// Limit is the most things to list, if set.
	Limit *int
}

// ParseFilter reads the filter from the request's query parameters, writing a BadRequest response and
// returning ok=false if one is invalid or user_id is missing:
//
//   - user_id is whose things to list. It's required, and can be repeated.
//   - until is an RFC 3339 time, which leaves out things from after it. It's optional.
//   - limit is the most things to list, at least 1. It's optional.
func ParseFilter(w http.ResponseWriter, r *http.Request) (filter Filter, ok bool) {
	query := r.URL.Query()

	for _, value := range query["user_id"] {
		id, err := user.ParseUserId(value)
		if err != nil {
			http.Error(w, "Invalid user_id", http.StatusBadRequest)
			return Filter{}, false
		}
		filter.UserIds = append(filter.UserIds, id)
	}
	if len(filter.UserIds) == 0 {
		http.Error(w, "user_id is required", http.StatusBadRequest)
		return Filter{}, false
	}

	if query.Has("until") {
		until, err := time.Parse(time.RFC3339, query.Get("until"))
		if err != nil {
			http.Error(w, "Invalid until", http.StatusBadRequest)
			return Filter{}, false
		}
		// The columns hold UTC without a time zone, and pgx drops a time's offset instead of converting it.
		filter.Until = new(until.UTC())
	}

	if query.Has("limit") {
		limit, err := strconv.Atoi(query.Get("limit"))
		if err != nil || limit < 1 {
			http.Error(w, "Invalid limit", http.StatusBadRequest)
			return Filter{}, false
		}
		filter.Limit = &limit
	}

	return filter, true
}

type FriendRepository interface {
	AreFriends(ctx context.Context, userId uint32, otherId uint32) (bool, error)
}

// CheckAccess returns ErrNotFriends unless everyone in filter.UserIds is either userId or a friend of
// theirs, whether or not they exist.
func (filter Filter) CheckAccess(ctx context.Context, friendRepo FriendRepository, userId uint32) error {
	for _, ownerId := range filter.UserIds {
		if ownerId == userId {
			continue
		}
		friends, err := friendRepo.AreFriends(ctx, userId, ownerId)
		if err != nil {
			return err
		}
		if !friends {
			return ErrNotFriends
		}
	}
	return nil
}
