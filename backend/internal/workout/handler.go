package workout

import (
	"context"
	"errors"
	"fmt"
	"net/http"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/exercise"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/httpx"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/identity"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
)

type WorkoutService interface {
	GetWorkout(context.Context, uint32, uuid.UUID) (Workout, error)
	GetWorkouts(ctx context.Context, userId uint32, filter Filter) ([]Workout, error)
	PutWorkout(context.Context, uint32, Workout) (stored Workout, created bool, err error)
	DeleteWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) error
}

type WorkoutHandler struct {
	service WorkoutService
}

func NewWorkoutHandler(service WorkoutService) *WorkoutHandler {
	return &WorkoutHandler{service: service}
}

type workoutSet struct {
	Reps        uint8  `json:"reps"`
	WeightGrams uint32 `json:"weight_grams"`
}

type WorkoutResponse struct {
	WorkoutId    uuid.UUID                  `json:"workout_id"`
	UserId       uint32                     `json:"user_id"`
	TemplateId   uuid.UUID                  `json:"template_id"`
	TemplateName string                     `json:"template_name"`
	StartedAt    time.Time                  `json:"started_at"`
	CompletedAt  time.Time                  `json:"completed_at"`
	Exercises    []set.ExerciseSetsResponse `json:"exercises"`
}

// toWorkoutResponse groups the workout's flat set list by exercise.
func toWorkoutResponse(workout Workout) WorkoutResponse {
	return WorkoutResponse{
		WorkoutId:    workout.WorkoutId,
		UserId:       workout.Template.UserId,
		TemplateId:   workout.Template.TemplateId,
		TemplateName: workout.Template.TemplateName,
		StartedAt:    workout.StartedAt,
		CompletedAt:  workout.CompletedAt,
		Exercises:    set.GroupByExercise(workout.Sets),
	}
}

// GetWorkout responds with the workout with the workout_id in the path, which is the user's own or a
// friend's. Anyone else's is 404 Not Found, as if it didn't exist.
func (h *WorkoutHandler) GetWorkout(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	workoutId, err := uuid.Parse(r.PathValue("workoutId"))
	if err != nil {
		http.Error(w, "Invalid workout_id", http.StatusBadRequest)
		return
	}

	workout, err := h.service.GetWorkout(r.Context(), userId, workoutId)
	switch {
	case errors.Is(err, ErrWorkoutNotFound):
		http.Error(w, "Workout not found", http.StatusNotFound)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	httpx.WriteJSON(w, http.StatusOK, toWorkoutResponse(workout))
}

type WorkoutsResponse struct {
	Workouts []WorkoutResponse `json:"workouts"`
}

func toWorkoutsResponse(workouts []Workout) WorkoutsResponse {
	workoutsResponse := make([]WorkoutResponse, len(workouts))
	for i, wo := range workouts {
		workoutsResponse[i] = toWorkoutResponse(wo)
	}
	return WorkoutsResponse{Workouts: workoutsResponse}
}

// GetWorkouts lists workouts with their sets, newest first. The query parameters are those of
// listing.ParseFilter: user_id says whose, which can be the user's own and their friends', and until
// compares with completed_at. Asking for the workouts of someone who isn't a friend is 403 Forbidden,
// whether or not they exist.
//
// An optional template_id query parameter lists only workouts logged under that template. If it isn't a
// template of one of the listed users it is 404 Not Found rather than an empty list, so clients can tell
// it apart from a template with no workouts yet.
func (h *WorkoutHandler) GetWorkouts(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	listFilter, ok := listing.ParseFilter(w, r)
	if !ok {
		return
	}
	filter := Filter{Filter: listFilter}
	if query := r.URL.Query(); query.Has("template_id") {
		templateId, err := uuid.Parse(query.Get("template_id"))
		if err != nil {
			http.Error(w, "Invalid template_id", http.StatusBadRequest)
			return
		}
		filter.TemplateId = &templateId
	}

	workouts, err := h.service.GetWorkouts(r.Context(), userId, filter)
	switch {
	case errors.Is(err, ErrTemplateNotFound):
		http.Error(w, "Template not found", http.StatusNotFound)
		return
	case errors.Is(err, listing.ErrNotFriends):
		http.Error(w, "Not friends with this user", http.StatusForbidden)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	httpx.WriteJSON(w, http.StatusOK, toWorkoutsResponse(workouts))
}

type workoutRequestExercise struct {
	ExerciseId uuid.UUID    `json:"exercise_id"`
	Sets       []workoutSet `json:"sets"`
}

// toSets flattens the exercise groups of a request into a flat list of sets,
// keeping the order they were sent in.
func toSets(exercises []workoutRequestExercise) []set.Set {
	var sets []set.Set
	for _, e := range exercises {
		for _, s := range e.Sets {
			sets = append(sets, set.Set{
				Exercise:    exercise.Exercise{ExerciseId: e.ExerciseId},
				Reps:        s.Reps,
				WeightGrams: s.WeightGrams,
			})
		}
	}
	return sets
}

// writeWorkoutError maps an error from the workout service to an HTTP
// response, falling back to a logged 500 for anything unexpected.
func writeWorkoutError(w http.ResponseWriter, err error) {
	switch {
	case errors.Is(err, ErrWorkoutIdTaken):
		http.Error(w, "workout_id is already in use", http.StatusConflict)
	case errors.Is(err, ErrSetsRequired):
		http.Error(w, "exercises must contain at least one set", http.StatusBadRequest)
	case errors.Is(err, ErrRepsRequired):
		http.Error(w, "reps must be greater than zero", http.StatusBadRequest)
	case errors.Is(err, ErrWeightGramsOutOfRange):
		http.Error(w, "weight_grams is out of range", http.StatusBadRequest)
	case errors.Is(err, ErrStartedAtRequired):
		http.Error(w, "started_at is required", http.StatusBadRequest)
	case errors.Is(err, ErrCompletedAtRequired):
		http.Error(w, "completed_at is required", http.StatusBadRequest)
	case errors.Is(err, ErrStartedAfterCompleted):
		http.Error(w, "started_at must not be after completed_at", http.StatusBadRequest)
	case errors.Is(err, template.ErrTemplateNameRequired):
		http.Error(w, "template_name is required when template_id is omitted", http.StatusBadRequest)
	case errors.Is(err, template.ErrTemplateNameTooLong):
		http.Error(w, fmt.Sprintf("template_name must be at most %d characters", template.MaxTemplateNameLength), http.StatusBadRequest)
	case errors.Is(err, ErrExerciseNotFound):
		http.Error(w, "Unknown exercise_id", http.StatusBadRequest)
	case errors.Is(err, ErrTemplateNotFound):
		http.Error(w, "Unknown template_id", http.StatusBadRequest)
	case errors.Is(err, template.ErrTemplateAlreadyExists):
		http.Error(w, "Template already exists", http.StatusConflict)
	default:
		httpx.InternalError(w, err)
	}
}

// putWorkoutRequest's TemplateName only matters when the PUT creates the
// workout and there is no TemplateId.
type putWorkoutRequest struct {
	TemplateId   uuid.UUID                `json:"template_id"`
	TemplateName string                   `json:"template_name"`
	StartedAt    time.Time                `json:"started_at"`
	CompletedAt  time.Time                `json:"completed_at"`
	Exercises    []workoutRequestExercise `json:"exercises"`
}

// PutWorkout makes the user's workout with the workout_id in the path match
// the body, so sending the same body again changes nothing. A workout that
// doesn't exist yet is created and gets 201 Created; an existing one has its
// times, sets and template replaced and gets 200 OK. A client that logged
// workouts offline can PUT each under the id it chose, as often as it needs to.
//
// Without a template_id, a new workout is logged under a new template named
// template_name, and an existing one keeps its template. A template_id or
// exercise_id the user can't use is 400 Bad Request. A workout_id belonging to
// another user's workout is 409 Conflict, and so is a template_name one of the
// user's templates already has.
func (h *WorkoutHandler) PutWorkout(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	workoutId, err := uuid.Parse(r.PathValue("workoutId"))
	if err != nil {
		http.Error(w, "Invalid workout_id", http.StatusBadRequest)
		return
	}

	var req putWorkoutRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	stored, created, err := h.service.PutWorkout(r.Context(), userId, Workout{
		WorkoutId:   workoutId,
		StartedAt:   req.StartedAt,
		CompletedAt: req.CompletedAt,
		Template:    template.Template{TemplateId: req.TemplateId, TemplateName: req.TemplateName},
		Sets:        toSets(req.Exercises),
	})
	if err != nil {
		writeWorkoutError(w, err)
		return
	}

	status := http.StatusOK
	if created {
		status = http.StatusCreated
	}
	httpx.WriteJSON(w, status, toWorkoutResponse(stored))
}

// DeleteWorkout deletes the user's workout with the workout_id in the path and responds
// 204 No Content, also if they have no such workout. Its template stays.
func (h *WorkoutHandler) DeleteWorkout(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	workoutId, err := uuid.Parse(r.PathValue("workoutId"))
	if err != nil {
		http.Error(w, "Invalid workout_id", http.StatusBadRequest)
		return
	}

	if err := h.service.DeleteWorkout(r.Context(), userId, workoutId); err != nil {
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}
