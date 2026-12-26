package workout

import (
	"errors"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
)

var ErrWorkoutNotFound = errors.New("workout not found")
var ErrTemplateNotFound = errors.New("template not found")
var ErrExerciseNotFound = errors.New("exercise not found")
var ErrSetsRequired = errors.New("workout must contain at least one set")
var ErrRepsRequired = errors.New("reps must be greater than zero")
var ErrWeightGramsOutOfRange = errors.New("weight_grams is out of range")
var ErrStartedAtRequired = errors.New("started_at is required")
var ErrCompletedAtRequired = errors.New("completed_at is required")
var ErrStartedAfterCompleted = errors.New("started_at must not be after completed_at")
var ErrWorkoutIdTaken = errors.New("workout id is already in use")

// A Filter narrows a list of workouts, sorted newest first.
type Filter struct {
	listing.Filter
	// TemplateId leaves out workouts logged under other templates, if set.
	TemplateId *uuid.UUID
}

// A Workout with Template.TemplateId unset is stored under a newly created
// template named Template.TemplateName.
type Workout struct {
	WorkoutId   uuid.UUID
	StartedAt   time.Time
	CompletedAt time.Time
	Template    template.Template
	Sets        []set.Set
}
