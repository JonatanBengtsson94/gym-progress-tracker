package auth

import (
	"maps"
	"sync"
	"time"
	"uuid"
)

// InMemorySessionRepository keeps the sessions in memory, so a restart of the
// backend ends them all. A session expires once it has gone unused for the
// session duration.
type InMemorySessionRepository struct {
	mu              sync.Mutex
	sessions        map[uuid.UUID]Session
	sessionDuration time.Duration
	now             func() time.Time
}

func NewInMemorySessionRepository(sessionDuration time.Duration) *InMemorySessionRepository {
	return &InMemorySessionRepository{
		sessions:        make(map[uuid.UUID]Session),
		sessionDuration: sessionDuration,
		now:             time.Now,
	}
}

// RenewSession returns the session and moves its expiry a full session
// duration ahead.
func (r *InMemorySessionRepository) RenewSession(sessionId uuid.UUID) (Session, error) {
	r.mu.Lock()
	defer r.mu.Unlock()

	session, ok := r.sessions[sessionId]
	if !ok || r.now().After(session.ExpiresAt) {
		return Session{}, ErrSessionNotFound
	}

	session.ExpiresAt = r.now().Add(r.sessionDuration)
	r.sessions[sessionId] = session

	return session, nil
}

// CreateSession starts a session for the user and removes the expired ones.
func (r *InMemorySessionRepository) CreateSession(userID uint32) Session {
	r.mu.Lock()
	defer r.mu.Unlock()

	now := r.now()
	maps.DeleteFunc(r.sessions, func(_ uuid.UUID, s Session) bool { return now.After(s.ExpiresAt) })

	session := Session{
		UserId:    userID,
		SessionId: uuid.New(),
		ExpiresAt: now.Add(r.sessionDuration),
	}

	r.sessions[session.SessionId] = session

	return session
}
