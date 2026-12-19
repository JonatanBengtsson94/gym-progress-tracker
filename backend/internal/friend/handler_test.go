package friend_test

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/identity"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

type mockFriendService struct {
	getFriendsFunc    func(ctx context.Context, userId uint32) (friend.Friends, error)
	sendRequestFunc   func(ctx context.Context, userId uint32, userName string) error
	acceptRequestFunc func(ctx context.Context, userId uint32, otherId uint32) error
	removeFriendFunc  func(ctx context.Context, userId uint32, otherId uint32) error
}

func (m *mockFriendService) GetFriends(ctx context.Context, userId uint32) (friend.Friends, error) {
	return m.getFriendsFunc(ctx, userId)
}

func (m *mockFriendService) SendRequest(ctx context.Context, userId uint32, userName string) error {
	return m.sendRequestFunc(ctx, userId, userName)
}

func (m *mockFriendService) AcceptRequest(ctx context.Context, userId uint32, otherId uint32) error {
	return m.acceptRequestFunc(ctx, userId, otherId)
}

func (m *mockFriendService) RemoveFriend(ctx context.Context, userId uint32, otherId uint32) error {
	return m.removeFriendFunc(ctx, userId, otherId)
}

func authenticated(req *http.Request) *http.Request {
	return req.WithContext(identity.ContextWithUserId(req.Context(), 1))
}

func newFriendRequest(method, userId string) *http.Request {
	req := httptest.NewRequest(method, "/friends/"+userId, nil)
	req.SetPathValue("userId", userId)
	return req
}

func TestFriendHandler_GetFriends_NoFriends(t *testing.T) {
	service := &mockFriendService{
		getFriendsFunc: func(ctx context.Context, userId uint32) (friend.Friends, error) { return friend.Friends{}, nil },
	}

	rec := httptest.NewRecorder()
	friend.NewFriendHandler(service).GetFriends(rec, authenticated(httptest.NewRequest(http.MethodGet, "/friends", nil)))

	if rec.Code != http.StatusOK {
		t.Fatalf("expected status 200, got %d", rec.Code)
	}
	testutil.AssertJSONEqual(t, rec.Body.Bytes(), []byte(`{"friends":[],"incoming_requests":[],"sent_requests":[]}`))
}

func TestFriendHandler_GetFriends_ServiceError(t *testing.T) {
	service := &mockFriendService{
		getFriendsFunc: func(ctx context.Context, userId uint32) (friend.Friends, error) {
			return friend.Friends{}, errors.New("db exploded")
		},
	}

	rec := httptest.NewRecorder()
	friend.NewFriendHandler(service).GetFriends(rec, authenticated(httptest.NewRequest(http.MethodGet, "/friends", nil)))

	if rec.Code != http.StatusInternalServerError {
		t.Fatalf("expected status 500, got %d", rec.Code)
	}
}

func TestFriendHandler_SendRequest(t *testing.T) {
	tests := []struct {
		name       string
		err        error
		wantStatus int
	}{
		{"sent", nil, http.StatusNoContent},
		{"unknown user", user.ErrUserNotFound, http.StatusNotFound},
		{"oneself", friend.ErrCannotBefriendSelf, http.StatusBadRequest},
		{"other error", errors.New("db exploded"), http.StatusInternalServerError},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockFriendService{
				sendRequestFunc: func(ctx context.Context, userId uint32, userName string) error { return tt.err },
			}

			rec := httptest.NewRecorder()
			req := authenticated(httptest.NewRequest(http.MethodPost, "/friend-requests", strings.NewReader(`{"user_name":"bob"}`)))
			friend.NewFriendHandler(service).SendRequest(rec, req)

			if rec.Code != tt.wantStatus {
				t.Fatalf("expected status %d, got %d", tt.wantStatus, rec.Code)
			}
		})
	}
}

func TestFriendHandler_SendRequest_MalformedBody(t *testing.T) {
	rec := httptest.NewRecorder()
	req := authenticated(httptest.NewRequest(http.MethodPost, "/friend-requests", strings.NewReader(`not-json`)))
	friend.NewFriendHandler(&mockFriendService{}).SendRequest(rec, req)

	if rec.Code != http.StatusBadRequest {
		t.Fatalf("expected status 400, got %d", rec.Code)
	}
}

func TestFriendHandler_AcceptRequest(t *testing.T) {
	tests := []struct {
		name       string
		err        error
		wantStatus int
	}{
		{"accepted", nil, http.StatusNoContent},
		{"no request", friend.ErrRequestNotFound, http.StatusNotFound},
		{"other error", errors.New("db exploded"), http.StatusInternalServerError},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			var gotUserId, gotOtherId uint32
			service := &mockFriendService{
				acceptRequestFunc: func(ctx context.Context, userId uint32, otherId uint32) error {
					gotUserId, gotOtherId = userId, otherId
					return tt.err
				},
			}

			rec := httptest.NewRecorder()
			friend.NewFriendHandler(service).AcceptRequest(rec, authenticated(newFriendRequest(http.MethodPut, "2")))

			if rec.Code != tt.wantStatus {
				t.Fatalf("expected status %d, got %d", tt.wantStatus, rec.Code)
			}
			if gotUserId != 1 || gotOtherId != 2 {
				t.Errorf("expected user 1 to accept user 2, got %d and %d", gotUserId, gotOtherId)
			}
		})
	}
}

func TestFriendHandler_RemoveFriend(t *testing.T) {
	tests := []struct {
		name       string
		err        error
		wantStatus int
	}{
		{"removed", nil, http.StatusNoContent},
		{"other error", errors.New("db exploded"), http.StatusInternalServerError},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			var gotUserId, gotOtherId uint32
			service := &mockFriendService{
				removeFriendFunc: func(ctx context.Context, userId uint32, otherId uint32) error {
					gotUserId, gotOtherId = userId, otherId
					return tt.err
				},
			}

			rec := httptest.NewRecorder()
			friend.NewFriendHandler(service).RemoveFriend(rec, authenticated(newFriendRequest(http.MethodDelete, "2")))

			if rec.Code != tt.wantStatus {
				t.Fatalf("expected status %d, got %d", tt.wantStatus, rec.Code)
			}
			if gotUserId != 1 || gotOtherId != 2 {
				t.Errorf("expected user 1 to remove user 2, got %d and %d", gotUserId, gotOtherId)
			}
		})
	}
}

func TestFriendHandler_InvalidUserId(t *testing.T) {
	handler := friend.NewFriendHandler(&mockFriendService{})
	// The last one is a uint32 that the database's int4 can't hold.
	for _, userId := range []string{"abc", "-1", "2147483648"} {
		for method, handle := range map[string]http.HandlerFunc{
			http.MethodPut:    handler.AcceptRequest,
			http.MethodDelete: handler.RemoveFriend,
		} {
			rec := httptest.NewRecorder()
			handle(rec, authenticated(newFriendRequest(method, userId)))
			if rec.Code != http.StatusBadRequest {
				t.Errorf("%s with user id %s: expected status 400, got %d", method, userId, rec.Code)
			}
		}
	}
}
