package auth_test

import (
	"errors"
	"sync"
	"testing"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/auth"
)

// fakeClock is a time that only moves when a test advances it.
type fakeClock struct{ now time.Time }

func (c *fakeClock) Now() time.Time { return c.now }

func (c *fakeClock) Advance(d time.Duration) { c.now = c.now.Add(d) }

func newRepoWithClock(sessionDuration time.Duration) (*auth.InMemorySessionRepository, *fakeClock) {
	repo := auth.NewInMemorySessionRepository(sessionDuration)
	clock := &fakeClock{now: time.Date(2026, 12, 21, 12, 0, 0, 0, time.UTC)}
	auth.SetClock(repo, clock.Now)
	return repo, clock
}

func TestInMemorySessionRepository_CreateAndRenewSession(t *testing.T) {
	repo, _ := newRepoWithClock(time.Hour)

	created := repo.CreateSession(1)

	got, err := repo.RenewSession(created.SessionId)
	if err != nil {
		t.Fatalf("RenewSession returned error: %v", err)
	}

	if got != created {
		t.Errorf("RenewSession() = %+v, want %+v", got, created)
	}
}

func TestInMemorySessionRepository_RenewSession_MovesExpiryAhead(t *testing.T) {
	repo, clock := newRepoWithClock(time.Hour)
	created := repo.CreateSession(1)

	clock.Advance(45 * time.Minute)
	if _, err := repo.RenewSession(created.SessionId); err != nil {
		t.Fatalf("RenewSession returned error: %v", err)
	}
	clock.Advance(45 * time.Minute)

	got, err := repo.RenewSession(created.SessionId)
	if err != nil {
		t.Fatalf("Expected a session used within the session duration to be kept, got %v", err)
	}
	if want := clock.Now().Add(time.Hour); !got.ExpiresAt.Equal(want) {
		t.Errorf("ExpiresAt = %v, want %v", got.ExpiresAt, want)
	}
}

func TestInMemorySessionRepository_RenewSession_ExpiredAfterGoingUnused(t *testing.T) {
	repo, clock := newRepoWithClock(time.Hour)
	created := repo.CreateSession(1)

	clock.Advance(time.Hour + time.Second)

	_, err := repo.RenewSession(created.SessionId)
	if !errors.Is(err, auth.ErrSessionNotFound) {
		t.Fatalf("Expected ErrSessionNotFound for a session unused for longer than the session duration, got %v", err)
	}
}

func TestInMemorySessionRepository_CreateSession_RemovesExpiredSessions(t *testing.T) {
	repo, clock := newRepoWithClock(time.Hour)
	repo.CreateSession(1)
	clock.Advance(30 * time.Minute)
	kept := repo.CreateSession(2)
	clock.Advance(45 * time.Minute)

	repo.CreateSession(3)

	if got := auth.SessionCount(repo); got != 2 {
		t.Errorf("SessionCount() = %d, want 2", got)
	}
	if _, err := repo.RenewSession(kept.SessionId); err != nil {
		t.Errorf("Expected the unexpired session to be kept, got %v", err)
	}
}

func TestInMemorySessionRepository_RenewSession_NotFound(t *testing.T) {
	repo := auth.NewInMemorySessionRepository(time.Hour)

	_, err := repo.RenewSession(uuid.New())
	if !errors.Is(err, auth.ErrSessionNotFound) {
		t.Fatalf("Expected ErrSessionNotFound, got %v", err)
	}
}

func TestInMemorySessionRepository_RenewSession_Expired(t *testing.T) {
	repo := auth.NewInMemorySessionRepository(-time.Minute)

	created := repo.CreateSession(1)

	_, err := repo.RenewSession(created.SessionId)
	if !errors.Is(err, auth.ErrSessionNotFound) {
		t.Fatalf("Expected ErrSessionNotFound for expired session, got %v", err)
	}
}

func TestInMemorySessionRepository_ConcurrentAccess(t *testing.T) {
	repo := auth.NewInMemorySessionRepository(time.Hour)

	var wg sync.WaitGroup
	errs := make(chan error, 20)

	for i := range 20 {
		wg.Add(1)
		go func(userId uint32) {
			defer wg.Done()

			session := repo.CreateSession(userId)

			if _, err := repo.RenewSession(session.SessionId); err != nil {
				errs <- err
			}
		}(uint32(i))
	}

	wg.Wait()
	close(errs)

	for err := range errs {
		t.Errorf("concurrent access returned error: %v", err)
	}
}
