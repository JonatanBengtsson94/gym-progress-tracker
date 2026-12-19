package friend_test

import (
	"bytes"
	"context"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

func TestFriendContract_GetFriends(t *testing.T) {
	service := &mockFriendService{
		getFriendsFunc: func(ctx context.Context, userId uint32) (friend.Friends, error) {
			return friend.Friends{
				Friends:          []user.User{{UserId: 2, UserName: "bob", FirstName: "Bob", LastName: "Brown"}},
				IncomingRequests: []user.User{{UserId: 3, UserName: "carol", FirstName: "Carol", LastName: "Clark"}},
				SentRequests:     []user.User{{UserId: 4, UserName: "dave", FirstName: "Dave", LastName: "Davis"}},
			}, nil
		},
	}

	rec := httptest.NewRecorder()
	friend.NewFriendHandler(service).GetFriends(rec, authenticated(httptest.NewRequest(http.MethodGet, "/friends", nil)))

	testutil.AssertJSONEqual(t, rec.Body.Bytes(), testutil.ContractFile(t, "get_friends.response.json"))
}

func TestFriendContract_SendRequest(t *testing.T) {
	var gotUserName string
	service := &mockFriendService{
		sendRequestFunc: func(ctx context.Context, userId uint32, userName string) error {
			gotUserName = userName
			return nil
		},
	}

	rec := httptest.NewRecorder()
	body := bytes.NewReader(testutil.ContractFile(t, "post_friend_requests.request.json"))
	friend.NewFriendHandler(service).SendRequest(rec, authenticated(httptest.NewRequest(http.MethodPost, "/friend-requests", body)))

	if gotUserName != "bob" {
		t.Errorf("expected the request to reach the service with user_name bob, got %q", gotUserName)
	}
}
