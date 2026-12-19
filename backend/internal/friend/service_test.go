package friend_test

import (
	"context"
	"errors"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

type mockFriendRepository struct {
	friend.FriendRepository
	sendRequestFunc func(ctx context.Context, userId uint32, otherId uint32) error
}

func (m *mockFriendRepository) SendRequest(ctx context.Context, userId uint32, otherId uint32) error {
	return m.sendRequestFunc(ctx, userId, otherId)
}

// mockUserRepository finds the users in it by username.
type mockUserRepository []user.User

func (m mockUserRepository) GetUserByUsername(ctx context.Context, username string) (user.User, error) {
	for _, u := range m {
		if u.UserName == username {
			return u, nil
		}
	}
	return user.User{}, user.ErrUserNotFound
}

func TestFriendService_SendRequest(t *testing.T) {
	var gotUserId, gotOtherId uint32
	repo := &mockFriendRepository{
		sendRequestFunc: func(ctx context.Context, userId uint32, otherId uint32) error {
			gotUserId, gotOtherId = userId, otherId
			return nil
		},
	}

	service := friend.NewFriendService(repo, mockUserRepository{alice, bob})
	if err := service.SendRequest(t.Context(), alice.UserId, "bob"); err != nil {
		t.Fatalf("SendRequest returned error: %v", err)
	}
	if gotUserId != alice.UserId || gotOtherId != bob.UserId {
		t.Errorf("expected a request from %d to %d, got one from %d to %d", alice.UserId, bob.UserId, gotUserId, gotOtherId)
	}
}

func TestFriendService_SendRequest_Rejected(t *testing.T) {
	tests := []struct {
		name     string
		userName string
		wantErr  error
	}{
		{"unknown user", "nobody", user.ErrUserNotFound},
		{"oneself", "alice", friend.ErrCannotBefriendSelf},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			repo := &mockFriendRepository{
				sendRequestFunc: func(ctx context.Context, userId uint32, otherId uint32) error {
					t.Fatal("SendRequest should not reach the repository")
					return nil
				},
			}

			service := friend.NewFriendService(repo, mockUserRepository{alice, bob})
			if err := service.SendRequest(t.Context(), alice.UserId, tt.userName); !errors.Is(err, tt.wantErr) {
				t.Fatalf("expected %v, got %v", tt.wantErr, err)
			}
		})
	}
}
