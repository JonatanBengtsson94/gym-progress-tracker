-- FRIENDSHIPS

-- A friend request until accepted_at is set, and a friendship after.
CREATE TABLE friendships (
  friendship_id SERIAL PRIMARY KEY,
  requester_id INTEGER NOT NULL REFERENCES users(user_id),
  addressee_id INTEGER NOT NULL REFERENCES users(user_id),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  accepted_at TIMESTAMP,
  CONSTRAINT friendships_not_with_self CHECK (requester_id <> addressee_id)
);

-- Two users have at most one row between them, whoever sent the request.
CREATE UNIQUE INDEX uq_friendships_pair
  ON friendships (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id));

CREATE INDEX idx_friendships_requester_id
  ON friendships(requester_id);
CREATE INDEX idx_friendships_addressee_id
  ON friendships(addressee_id);
