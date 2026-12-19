package friend_test

import (
	"context"
	"errors"
	"log"
	"os"
	"path/filepath"
	"reflect"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
	"github.com/jackc/pgx/v5/pgxpool"
)

var testPool *pgxpool.Pool

// The seeded users.
var (
	alice = user.User{UserId: 1, UserName: "alice", FirstName: "Alice", LastName: "Anderson"}
	bob   = user.User{UserId: 2, UserName: "bob", FirstName: "Bob", LastName: "Brown"}
	carol = user.User{UserId: 3, UserName: "carol", FirstName: "Carol", LastName: "Clark"}
	dave  = user.User{UserId: 4, UserName: "dave", FirstName: "dave", LastName: "Davis"}
)

func TestMain(m *testing.M) {
	ctx := context.Background()

	pool, teardown, err := testutil.StartPostgres(
		ctx,
		filepath.Join("..", "..", "..", "database", "migrations", "*.sql"),
		filepath.Join("testdata", "seed.sql"),
	)
	if err != nil {
		log.Fatalf("failed to set up test database: %v", err)
	}
	testPool = pool

	code := m.Run()

	teardown()
	os.Exit(code)
}

// newRepo returns a repository over a database where nobody is friends.
func newRepo(t *testing.T) *friend.PostgresFriendRepository {
	t.Helper()
	if _, err := testPool.Exec(t.Context(), `DELETE FROM friendships`); err != nil {
		t.Fatalf("failed to clear friendships: %v", err)
	}
	return friend.NewPostgresFriendRepository(testPool)
}

func mustSend(t *testing.T, repo *friend.PostgresFriendRepository, from, to user.User) {
	t.Helper()
	if err := repo.SendRequest(t.Context(), from.UserId, to.UserId); err != nil {
		t.Fatalf("SendRequest returned error: %v", err)
	}
}

func mustAccept(t *testing.T, repo *friend.PostgresFriendRepository, by, from user.User) {
	t.Helper()
	if err := repo.AcceptRequest(t.Context(), by.UserId, from.UserId); err != nil {
		t.Fatalf("AcceptRequest returned error: %v", err)
	}
}

func assertFriends(t *testing.T, repo *friend.PostgresFriendRepository, of user.User, want friend.Friends) {
	t.Helper()
	got, err := repo.GetFriendsByUserId(t.Context(), of.UserId)
	if err != nil {
		t.Fatalf("GetFriendsByUserId returned error: %v", err)
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("friends of %s = %+v, want %+v", of.UserName, got, want)
	}
}

func TestFriendRepository_SendRequest(t *testing.T) {
	repo := newRepo(t)

	// Sending it again changes nothing.
	mustSend(t, repo, alice, bob)
	mustSend(t, repo, alice, bob)

	assertFriends(t, repo, alice, friend.Friends{SentRequests: []user.User{bob}})
	assertFriends(t, repo, bob, friend.Friends{IncomingRequests: []user.User{alice}})
	assertFriends(t, repo, carol, friend.Friends{})
}

func TestFriendRepository_SendRequest_AcceptsTheOthersRequest(t *testing.T) {
	repo := newRepo(t)

	mustSend(t, repo, alice, bob)
	mustSend(t, repo, bob, alice)

	assertFriends(t, repo, alice, friend.Friends{Friends: []user.User{bob}})
	assertFriends(t, repo, bob, friend.Friends{Friends: []user.User{alice}})
}

func TestFriendRepository_SendRequest_ToFriendKeepsFriendship(t *testing.T) {
	repo := newRepo(t)

	mustSend(t, repo, alice, bob)
	mustAccept(t, repo, bob, alice)
	mustSend(t, repo, alice, bob)
	mustSend(t, repo, bob, alice)

	assertFriends(t, repo, alice, friend.Friends{Friends: []user.User{bob}})
}

func TestFriendRepository_SendRequest_UnknownUser(t *testing.T) {
	repo := newRepo(t)

	if err := repo.SendRequest(t.Context(), alice.UserId, 999); err == nil {
		t.Fatal("expected an error for a user that doesn't exist")
	}
}

func TestFriendRepository_SendRequest_ToSelf(t *testing.T) {
	repo := newRepo(t)

	if err := repo.SendRequest(t.Context(), alice.UserId, alice.UserId); err == nil {
		t.Fatal("expected an error for a request to oneself")
	}
}

func TestFriendRepository_AcceptRequest(t *testing.T) {
	repo := newRepo(t)

	mustSend(t, repo, alice, bob)
	mustAccept(t, repo, bob, alice)
	assertFriends(t, repo, alice, friend.Friends{Friends: []user.User{bob}})
	assertFriends(t, repo, bob, friend.Friends{Friends: []user.User{alice}})

	// Accepting again changes nothing, whichever of them does it.
	mustAccept(t, repo, bob, alice)
	mustAccept(t, repo, alice, bob)
	assertFriends(t, repo, alice, friend.Friends{Friends: []user.User{bob}})
}

func TestFriendRepository_AcceptRequest_OwnRequest(t *testing.T) {
	repo := newRepo(t)
	mustSend(t, repo, alice, bob)

	err := repo.AcceptRequest(t.Context(), alice.UserId, bob.UserId)
	if !errors.Is(err, friend.ErrRequestNotFound) {
		t.Fatalf("expected ErrRequestNotFound, got %v", err)
	}
	assertFriends(t, repo, alice, friend.Friends{SentRequests: []user.User{bob}})
}

func TestFriendRepository_AcceptRequest_NoRequest(t *testing.T) {
	repo := newRepo(t)
	mustSend(t, repo, carol, bob)

	err := repo.AcceptRequest(t.Context(), bob.UserId, alice.UserId)
	if !errors.Is(err, friend.ErrRequestNotFound) {
		t.Fatalf("expected ErrRequestNotFound, got %v", err)
	}
	assertFriends(t, repo, bob, friend.Friends{IncomingRequests: []user.User{carol}})
}

func TestFriendRepository_RemoveFriend(t *testing.T) {
	for _, tt := range []struct {
		name     string
		accepted bool
		remover  user.User
		removed  user.User
	}{
		{"friend, by requester", true, alice, bob},
		{"friend, by addressee", true, bob, alice},
		{"cancel sent request", false, alice, bob},
		{"decline incoming request", false, bob, alice},
	} {
		t.Run(tt.name, func(t *testing.T) {
			repo := newRepo(t)
			mustSend(t, repo, alice, bob)
			if tt.accepted {
				mustAccept(t, repo, bob, alice)
			}
			mustSend(t, repo, alice, carol)
			mustSend(t, repo, bob, carol)

			// Removing again is fine too.
			for range 2 {
				if err := repo.RemoveFriend(t.Context(), tt.remover.UserId, tt.removed.UserId); err != nil {
					t.Fatalf("RemoveFriend returned error: %v", err)
				}
			}

			assertFriends(t, repo, alice, friend.Friends{SentRequests: []user.User{carol}})
			assertFriends(t, repo, bob, friend.Friends{SentRequests: []user.User{carol}})
		})
	}
}

func TestFriendRepository_GetFriends_SortedByName(t *testing.T) {
	repo := newRepo(t)
	for _, other := range []user.User{dave, carol, alice} {
		mustSend(t, repo, other, bob)
		mustAccept(t, repo, bob, other)
	}

	assertFriends(t, repo, bob, friend.Friends{Friends: []user.User{alice, carol, dave}})
}

func TestFriendRepository_AreFriends(t *testing.T) {
	repo := newRepo(t)
	assertAreFriends := func(want bool) {
		t.Helper()
		for _, pair := range [][2]user.User{{alice, bob}, {bob, alice}} {
			got, err := repo.AreFriends(t.Context(), pair[0].UserId, pair[1].UserId)
			if err != nil {
				t.Fatalf("AreFriends returned error: %v", err)
			}
			if got != want {
				t.Errorf("AreFriends(%s, %s) = %v, want %v", pair[0].UserName, pair[1].UserName, got, want)
			}
		}
	}

	// Each having a friend doesn't make them friends with each other.
	for _, other := range []user.User{alice, bob} {
		mustSend(t, repo, other, carol)
		mustAccept(t, repo, carol, other)
	}
	assertAreFriends(false)

	mustSend(t, repo, alice, bob)
	assertAreFriends(false)

	mustAccept(t, repo, bob, alice)
	assertAreFriends(true)
}
