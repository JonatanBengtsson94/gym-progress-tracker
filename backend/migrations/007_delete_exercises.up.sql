-- EXERCISES

-- Set once the user has deleted the exercise. The row stays, as logged sets refer to it.
ALTER TABLE exercises ADD COLUMN deleted_at TIMESTAMP;

DROP INDEX uq_exercises_user_name;
CREATE UNIQUE INDEX uq_exercises_user_name
  ON exercises (user_id, lower(exercise_name))
  WHERE user_id IS NOT NULL AND deleted_at IS NULL;
