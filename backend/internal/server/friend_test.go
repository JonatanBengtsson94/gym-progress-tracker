package server_test

import (
	"net/http"
	"net/http/httptest"
	"reflect"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/workout"
)

var (
	aliceResponse = user.UserResponse{UserId: 1, UserName: "alice", FirstName: "Alice", LastName: "Anderson"}
	bobResponse   = user.UserResponse{UserId: 2, UserName: "bob", FirstName: "Bob", LastName: "Brown"}
)

func clearFriendships(t *testing.T) {
	t.Helper()
	if _, err := testPool.Exec(t.Context(), `DELETE FROM friendships`); err != nil {
		t.Fatalf("failed to clear friendships: %v", err)
	}
}

func send(router http.Handler, method, token, path string) *httptest.ResponseRecorder {
	req := httptest.NewRequest(method, path, nil)
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	rec := httptest.NewRecorder()
	router.ServeHTTP(rec, req)
	return rec
}

func assertStatus(t *testing.T, rec *httptest.ResponseRecorder, want int) {
	t.Helper()
	if rec.Code != want {
		t.Fatalf("expected status %d, got %d: %s", want, rec.Code, rec.Body)
	}
}

func assertFriendsResponse(t *testing.T, router http.Handler, token string, want friend.FriendsResponse) {
	t.Helper()
	rec := send(router, http.MethodGet, token, "/friends")
	assertStatus(t, rec, http.StatusOK)
	if got := decodeBody[friend.FriendsResponse](t, rec); !reflect.DeepEqual(got, want) {
		t.Errorf("GET /friends = %+v, want %+v", got, want)
	}
}

func TestIntegration_RequestAcceptAndRemoveFriend(t *testing.T) {
	clearFriendships(t)
	router := newTestRouter(t)
	alice := mustLogin(t, router, "alice", "secret")
	bob := mustLogin(t, router, "bob", "secret")
	none := []user.UserResponse{}

	assertStatus(t, post(router, alice, "/friend-requests", `{"user_name":"bob"}`), http.StatusNoContent)
	assertFriendsResponse(t, router, alice, friend.FriendsResponse{Friends: none, IncomingRequests: none, SentRequests: []user.UserResponse{bobResponse}})
	assertFriendsResponse(t, router, bob, friend.FriendsResponse{Friends: none, IncomingRequests: []user.UserResponse{aliceResponse}, SentRequests: none})

	// Alice can't accept on Bob's behalf.
	assertStatus(t, send(router, http.MethodPut, alice, "/friends/2"), http.StatusNotFound)

	assertStatus(t, send(router, http.MethodPut, bob, "/friends/1"), http.StatusNoContent)
	assertFriendsResponse(t, router, alice, friend.FriendsResponse{Friends: []user.UserResponse{bobResponse}, IncomingRequests: none, SentRequests: none})
	assertFriendsResponse(t, router, bob, friend.FriendsResponse{Friends: []user.UserResponse{aliceResponse}, IncomingRequests: none, SentRequests: none})

	assertStatus(t, send(router, http.MethodDelete, alice, "/friends/2"), http.StatusNoContent)
	assertFriendsResponse(t, router, bob, friend.FriendsResponse{Friends: none, IncomingRequests: none, SentRequests: none})
}

func TestIntegration_SendFriendRequest_Errors(t *testing.T) {
	clearFriendships(t)
	router := newTestRouter(t)
	alice := mustLogin(t, router, "alice", "secret")

	assertStatus(t, post(router, alice, "/friend-requests", `{"user_name":"nobody"}`), http.StatusNotFound)
	assertStatus(t, post(router, alice, "/friend-requests", `{"user_name":"alice"}`), http.StatusBadRequest)
}

func TestIntegration_GetWorkoutsOfUser_OnlyWhileFriends(t *testing.T) {
	clearFriendships(t)
	router := newTestRouter(t)
	bob := mustLogin(t, router, "bob", "secret")
	carol := mustLogin(t, router, "carol", "secret")
	const carolsWorkouts = "/users/3/workouts"

	assertStatus(t, send(router, http.MethodGet, bob, carolsWorkouts), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, "/users/999/workouts"), http.StatusForbidden)

	// Asking isn't enough.
	assertStatus(t, post(router, bob, "/friend-requests", `{"user_name":"carol"}`), http.StatusNoContent)
	assertStatus(t, send(router, http.MethodGet, bob, carolsWorkouts), http.StatusForbidden)

	assertStatus(t, send(router, http.MethodPut, carol, "/friends/2"), http.StatusNoContent)
	rec := send(router, http.MethodGet, bob, carolsWorkouts)
	assertStatus(t, rec, http.StatusOK)
	got := decodeBody[workout.WorkoutsResponse](t, rec)
	if want := mustListWorkouts(t, router, carol); !reflect.DeepEqual(got, want) {
		t.Errorf("GET %s = %+v, want the list carol gets herself: %+v", carolsWorkouts, got, want)
	}

	assertStatus(t, send(router, http.MethodDelete, carol, "/friends/2"), http.StatusNoContent)
	assertStatus(t, send(router, http.MethodGet, bob, carolsWorkouts), http.StatusForbidden)
}

func TestIntegration_GetWorkoutsOfUser_Own(t *testing.T) {
	router := newTestRouter(t)
	carol := mustLogin(t, router, "carol", "secret")

	rec := send(router, http.MethodGet, carol, "/users/3/workouts")
	assertStatus(t, rec, http.StatusOK)
	if got := decodeBody[workout.WorkoutsResponse](t, rec); len(got.Workouts) != 1 {
		t.Errorf("expected carol's one workout, got %+v", got)
	}
}

func TestIntegration_Friends_NoToken(t *testing.T) {
	router := newTestRouter(t)

	for _, route := range []struct{ method, path string }{
		{http.MethodGet, "/friends"},
		{http.MethodGet, "/users/2/workouts"},
		{http.MethodPut, "/friends/2"},
		{http.MethodDelete, "/friends/2"},
		{http.MethodPost, "/friend-requests"},
	} {
		assertStatus(t, send(router, route.method, "", route.path), http.StatusUnauthorized)
	}
}
