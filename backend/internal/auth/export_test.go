package auth

import "time"

// SetClock makes the repository read the current time from now.
func SetClock(r *InMemorySessionRepository, now func() time.Time) {
	r.now = now
}

// SessionCount is how many sessions the repository keeps, expired ones included.
func SessionCount(r *InMemorySessionRepository) int {
	r.mu.Lock()
	defer r.mu.Unlock()

	return len(r.sessions)
}
