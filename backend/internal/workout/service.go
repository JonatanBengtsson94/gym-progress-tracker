package workout

import (
	"context"
	"strings"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
)

type WorkoutRepository interface {
	GetWorkoutByUserIdAndWorkoutId(context.Context, uint32, uuid.UUID) (Workout, error)
	GetWorkouts(context.Context, listing.Filter) ([]Workout, error)
	GetWorkoutsByUserIdAndTemplateId(context.Context, uint32, uuid.UUID) ([]Workout, error)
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

func (s *WorkoutServiceImpl) GetWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) (Workout, error) {
	return s.repo.GetWorkoutByUserIdAndWorkoutId(ctx, userId, workoutId)
}

// GetWorkouts lists workouts for userId, who can see their own and their friends'. Asking for anyone
// else's is listing.ErrNotFriends.
func (s *WorkoutServiceImpl) GetWorkouts(ctx context.Context, userId uint32, filter listing.Filter) ([]Workout, error) {
	if err := filter.CheckAccess(ctx, s.friendRepo, userId); err != nil {
		return nil, err
	}
	return s.repo.GetWorkouts(ctx, filter)
}

func (s *WorkoutServiceImpl) GetWorkoutsByTemplate(ctx context.Context, userId uint32, templateId uuid.UUID) ([]Workout, error) {
	return s.repo.GetWorkoutsByUserIdAndTemplateId(ctx, userId, templateId)
}

// PutWorkout makes the user's workout with workout.WorkoutId match workout:
// an existing one gets its times and sets replaced and keeps its template,
// and a missing one is created, under its template or a new one named
// Template.TemplateName. created reports which happened.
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
