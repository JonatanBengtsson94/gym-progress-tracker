package friend

import (
	"errors"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

var ErrCannotBefriendSelf = errors.New("cannot send a friend request to yourself")
var ErrRequestNotFound = errors.New("friend request not found")

// Friends is everyone a user is friends with or has a pending request with.
type Friends struct {
	Friends          []user.User
	IncomingRequests []user.User
	SentRequests     []user.User
}
