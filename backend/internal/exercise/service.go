package exercise

import (
	"cmp"
	"context"
	"slices"
	"strings"
	"uuid"
)

type ExerciseRepository interface {
	GetExercises(ctx context.Context, userId uint32) ([]Exercise, error)
	CreateExercise(context.Context, Exercise) (exercise Exercise, created bool, err error)
	ModifyExercise(context.Context, Exercise) (Exercise, error)
	DeleteExercise(ctx context.Context, userId uint32, exerciseId uuid.UUID) error
}

type ExerciseServiceImpl struct {
	repo ExerciseRepository
}

func NewExerciseService(repo ExerciseRepository) *ExerciseServiceImpl {
	return &ExerciseServiceImpl{repo: repo}
}

// GetExercises returns the global exercises and the user's own, sorted by name, ignoring case.
func (s *ExerciseServiceImpl) GetExercises(ctx context.Context, userId uint32) ([]Exercise, error) {
	exercises, err := s.repo.GetExercises(ctx, userId)
	if err != nil {
		return nil, err
	}
	// Sorted by id where names only differ in case, so the order is stable.
	slices.SortFunc(exercises, func(a, b Exercise) int {
		return cmp.Or(
			strings.Compare(strings.ToLower(a.ExerciseName), strings.ToLower(b.ExerciseName)),
			a.ExerciseId.Compare(b.ExerciseId),
		)
	})
	return exercises, nil
}

// CreateExercise stores exercise under the id the client chose for it, or a new one if it chose
// none. When the user can already see an exercise with that id or name, that one is returned
// instead, with created false.
func (s *ExerciseServiceImpl) CreateExercise(ctx context.Context, exercise Exercise) (Exercise, bool, error) {
	if err := validateExerciseName(exercise.ExerciseName); err != nil {
		return Exercise{}, false, err
	}
	if exercise.ExerciseId == uuid.Nil() {
		exercise.ExerciseId = uuid.NewV7()
	}
	return s.repo.CreateExercise(ctx, exercise)
}

func (s *ExerciseServiceImpl) ModifyExercise(ctx context.Context, exercise Exercise) (Exercise, error) {
	if err := validateExerciseName(exercise.ExerciseName); err != nil {
		return Exercise{}, err
	}
	return s.repo.ModifyExercise(ctx, exercise)
}

// DeleteExercise deletes the user's own exercise. Workouts logged with it keep it.
func (s *ExerciseServiceImpl) DeleteExercise(ctx context.Context, userId uint32, exerciseId uuid.UUID) error {
	return s.repo.DeleteExercise(ctx, userId, exerciseId)
}
