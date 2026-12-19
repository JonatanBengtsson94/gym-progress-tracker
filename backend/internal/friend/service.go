package friend

import (
	"context"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

type FriendRepository interface {
	GetFriendsByUserId(context.Context, uint32) (Friends, error)
	SendRequest(ctx context.Context, userId uint32, otherId uint32) error
	AcceptRequest(ctx context.Context, userId uint32, otherId uint32) error
	RemoveFriend(ctx context.Context, userId uint32, otherId uint32) error
}

type UserRepository interface {
	GetUserByUsername(context.Context, string) (user.User, error)
}

type FriendServiceImpl struct {
	repo     FriendRepository
	userRepo UserRepository
}

func NewFriendService(repo FriendRepository, userRepo UserRepository) *FriendServiceImpl {
	return &FriendServiceImpl{repo: repo, userRepo: userRepo}
}

func (s *FriendServiceImpl) GetFriends(ctx context.Context, userId uint32) (Friends, error) {
	return s.repo.GetFriendsByUserId(ctx, userId)
}

// SendRequest sends a friend request from userId to the user named userName, or makes them friends
// if that user has already sent userId one.
func (s *FriendServiceImpl) SendRequest(ctx context.Context, userId uint32, userName string) error {
	other, err := s.userRepo.GetUserByUsername(ctx, userName)
	if err != nil {
		return err
	}
	if other.UserId == userId {
		return ErrCannotBefriendSelf
	}
	return s.repo.SendRequest(ctx, userId, other.UserId)
}

func (s *FriendServiceImpl) AcceptRequest(ctx context.Context, userId uint32, otherId uint32) error {
	return s.repo.AcceptRequest(ctx, userId, otherId)
}

func (s *FriendServiceImpl) RemoveFriend(ctx context.Context, userId uint32, otherId uint32) error {
	return s.repo.RemoveFriend(ctx, userId, otherId)
}
