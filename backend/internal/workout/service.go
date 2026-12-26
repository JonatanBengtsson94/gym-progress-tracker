package workout

import (
	"context"
	"errors"
	"strings"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
)

type WorkoutRepository interface {
	GetWorkoutByWorkoutId(context.Context, uuid.UUID) (Workout, error)
	GetWorkouts(context.Context, Filter) ([]Workout, error)
	PutWorkout(context.Context, uint32, Workout) (stored Workout, created bool, err error)
	DeleteWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) error
}

type WorkoutServiceImpl struct {
	repo       WorkoutRepository
	friendRepo listing.FriendRepository
}

func NewWorkoutService(repo WorkoutRepository, friendRepo listing.FriendRepository) *WorkoutServiceImpl {
	return &WorkoutServiceImpl{repo: repo, friendRepo: friendRepo}
}

// GetWorkout returns a workout to userId, who can see their own and their friends'. Anyone else's is
// ErrWorkoutNotFound, as if it didn't exist.
func (s *WorkoutServiceImpl) GetWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) (Workout, error) {
	workout, err := s.repo.GetWorkoutByWorkoutId(ctx, workoutId)
	if err != nil {
		return Workout{}, err
	}
	owner := listing.Filter{UserIds: []uint32{workout.Template.UserId}}
	err = owner.CheckAccess(ctx, s.friendRepo, userId)
	if errors.Is(err, listing.ErrNotFriends) {
		return Workout{}, ErrWorkoutNotFound
	}
	if err != nil {
		return Workout{}, err
	}
	return workout, nil
}

// GetWorkouts lists workouts for userId, who can see their own and their friends'. Asking for anyone
// else's is listing.ErrNotFriends, and filtering by a template that isn't one of theirs is
// ErrTemplateNotFound.
func (s *WorkoutServiceImpl) GetWorkouts(ctx context.Context, userId uint32, filter Filter) ([]Workout, error) {
	if err := filter.CheckAccess(ctx, s.friendRepo, userId); err != nil {
		return nil, err
	}
	return s.repo.GetWorkouts(ctx, filter)
}

// PutWorkout makes the user's workout with workout.WorkoutId match workout:
// an existing one gets its times, sets and template replaced, and a missing
// one is created. created reports which happened. Without a
// Template.TemplateId, an existing workout keeps its template and a new one
// gets a new template named Template.TemplateName.
func (s *WorkoutServiceImpl) PutWorkout(ctx context.Context, userId uint32, workout Workout) (Workout, bool, error) {
	if err := validateSets(workout.Sets); err != nil {
		return Workout{}, false, err
	}
	if workout.StartedAt.IsZero() {
		return Workout{}, false, ErrStartedAtRequired
	}
	if workout.CompletedAt.IsZero() {
		return Workout{}, false, ErrCompletedAtRequired
	}
	if workout.StartedAt.After(workout.CompletedAt) {
		return Workout{}, false, ErrStartedAfterCompleted
	}
	workout.Template.TemplateName = strings.TrimSpace(workout.Template.TemplateName)
	if workout.Template.TemplateId == uuid.Nil() {
		if err := template.ValidateTemplateNameLength(workout.Template.TemplateName); err != nil {
			return Workout{}, false, err
		}
	}

	return s.repo.PutWorkout(ctx, userId, workout)
}

// DeleteWorkout deletes the user's workout and its sets. It does nothing if they have no such workout.
func (s *WorkoutServiceImpl) DeleteWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) error {
	return s.repo.DeleteWorkout(ctx, userId, workoutId)
}

func validateSets(sets []set.Set) error {
	if len(sets) == 0 {
		return ErrSetsRequired
	}
	for _, s := range sets {
		if s.Reps == 0 {
			return ErrRepsRequired
		}
	}
	return nil
}
