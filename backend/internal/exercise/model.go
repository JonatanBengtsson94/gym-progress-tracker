package exercise

import (
	"errors"
	"strings"
	"unicode/utf8"
	"uuid"
)

var ErrExerciseAlreadyExists = errors.New("exercise already exists")
var ErrExerciseNotFound = errors.New("exercise not found")
var ErrExerciseNameRequired = errors.New("exercise_name is required")
var ErrExerciseNameTooLong = errors.New("exercise name is too long")
var ErrCannotModifyGlobalExercise = errors.New("cannot modify a global exercise")
var ErrExerciseIdTaken = errors.New("exercise id belongs to another user's exercise")

// MaxExerciseNameLength is the most characters an exercise name can have, as the exercises table
// stores it in a VARCHAR(100).
const MaxExerciseNameLength = 100

// validateExerciseName is ErrExerciseNameRequired when name is blank and ErrExerciseNameTooLong when it
// has more than MaxExerciseNameLength characters.
func validateExerciseName(name string) error {
	if strings.TrimSpace(name) == "" {
		return ErrExerciseNameRequired
	}
	if utf8.RuneCountInString(name) > MaxExerciseNameLength {
		return ErrExerciseNameTooLong
	}
	return nil
}

// Exercise has UserId 0 when it is a global exercise, which every user can see.
type Exercise struct {
	ExerciseId   uuid.UUID
	UserId       uint32
	ExerciseName string
}
