package server_test

import (
	"net/http"
	"net/http/httptest"
	"reflect"
	"testing"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/friend"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/measurement"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/testutil"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/user"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/workout"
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

func TestIntegration_ListsOfUsers_OnlyWhileFriends(t *testing.T) {
	clearFriendships(t)
	router := newTestRouter(t)
	bob := mustLogin(t, router, "bob", "secret")
	carol := mustLogin(t, router, "carol", "secret")
	measurementId := uuid.NewV7()
	path := "/measurements/" + measurementId.String()
	assertStatus(t, sendBody(router, http.MethodPut, carol, path, `{"measured_at":"2026-09-30T06:30:00Z","weight_grams":62500}`), http.StatusCreated)
	defer send(router, http.MethodDelete, carol, path)
	const workouts, measurements = "/workouts?user_id=2&user_id=3", "/measurements?user_id=2&user_id=3"
	// Both are carol's.
	carolsWorkout := "/workouts/" + testutil.Id(10).String()
	carolsTemplate := "template_id=" + testutil.Id(10).String()

	assertStatus(t, send(router, http.MethodGet, bob, workouts), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, measurements), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, "/workouts?user_id=999"), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, "/measurements?user_id=999"), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, carolsWorkout), http.StatusNotFound)
	assertStatus(t, send(router, http.MethodGet, bob, "/workouts?user_id=3&"+carolsTemplate), http.StatusForbidden)

	// Asking isn't enough.
	assertStatus(t, post(router, bob, "/friend-requests", `{"user_name":"carol"}`), http.StatusNoContent)
	assertStatus(t, send(router, http.MethodGet, bob, workouts), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, measurements), http.StatusForbidden)

	assertStatus(t, send(router, http.MethodPut, carol, "/friends/2"), http.StatusNoContent)

	rec := send(router, http.MethodGet, bob, workouts)
	assertStatus(t, rec, http.StatusOK)
	var carols []workout.WorkoutResponse
	for _, w := range decodeBody[workout.WorkoutsResponse](t, rec).Workouts {
		if w.UserId == 3 {
			carols = append(carols, w)
		}
	}
	if want := mustListWorkouts(t, router, carol, carolId).Workouts; !reflect.DeepEqual(carols, want) {
		t.Errorf("GET %s has %+v of carol, want the list she gets herself: %+v", workouts, carols, want)
	}

	rec = send(router, http.MethodGet, bob, carolsWorkout)
	assertStatus(t, rec, http.StatusOK)
	if got, want := decodeBody[workout.WorkoutResponse](t, rec), mustGetWorkout(t, router, carol, testutil.Id(10)); !reflect.DeepEqual(got, want) {
		t.Errorf("GET %s = %+v, want what carol gets herself: %+v", carolsWorkout, got, want)
	}

	rec = send(router, http.MethodGet, bob, "/workouts?user_id=3&"+carolsTemplate)
	assertStatus(t, rec, http.StatusOK)
	if got := decodeBody[workout.WorkoutsResponse](t, rec).Workouts; len(got) != 1 || got[0].WorkoutId != testutil.Id(10) {
		t.Errorf("expected carol's workout under the template, got %+v", got)
	}
	// The template isn't bob's.
	assertStatus(t, send(router, http.MethodGet, bob, "/workouts?user_id=2&"+carolsTemplate), http.StatusNotFound)

	rec = send(router, http.MethodGet, bob, measurements)
	assertStatus(t, rec, http.StatusOK)
	got := decodeBody[measurement.MeasurementsResponse](t, rec).Measurements
	if len(got) != 1 || got[0].MeasurementId != measurementId || got[0].UserId != 3 {
		t.Errorf("expected carol's measurement, got %+v", got)
	}

	assertStatus(t, send(router, http.MethodDelete, carol, "/friends/2"), http.StatusNoContent)
	assertStatus(t, send(router, http.MethodGet, bob, workouts), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, measurements), http.StatusForbidden)
	assertStatus(t, send(router, http.MethodGet, bob, carolsWorkout), http.StatusNotFound)
}

func TestIntegration_Friends_NoToken(t *testing.T) {
	router := newTestRouter(t)

	for _, route := range []struct{ method, path string }{
		{http.MethodGet, "/friends"},
		{http.MethodGet, "/workouts?user_id=2"},
		{http.MethodGet, "/measurements?user_id=2"},
		{http.MethodPut, "/friends/2"},
		{http.MethodDelete, "/friends/2"},
		{http.MethodPost, "/friend-requests"},
	} {
		assertStatus(t, send(router, route.method, "", route.path), http.StatusUnauthorized)
	}
}
