package exercise

import (
	"context"
	"errors"
	"fmt"
	"net/http"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/httpx"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/identity"
)

type ExerciseService interface {
	GetExercises(context.Context, uint32) ([]Exercise, error)
	CreateExercise(context.Context, Exercise) (exercise Exercise, created bool, err error)
	ModifyExercise(context.Context, Exercise) (Exercise, error)
	DeleteExercise(ctx context.Context, userId uint32, exerciseId uuid.UUID) error
}

type ExerciseHandler struct {
	service ExerciseService
}

func NewExerciseHandler(service ExerciseService) *ExerciseHandler {
	return &ExerciseHandler{service: service}
}

type createExerciseRequest struct {
	ExerciseId   uuid.UUID `json:"exercise_id"`
	ExerciseName string    `json:"exercise_name"`
}

type modifyExerciseRequest struct {
	ExerciseName string `json:"exercise_name"`
}

// ExerciseResponse has a nil UserId for a global exercise.
type ExerciseResponse struct {
	ExerciseId   uuid.UUID `json:"exercise_id"`
	UserId       *uint32   `json:"user_id"`
	ExerciseName string    `json:"exercise_name"`
}

func toExerciseResponse(exercise Exercise) ExerciseResponse {
	response := ExerciseResponse{ExerciseId: exercise.ExerciseId, ExerciseName: exercise.ExerciseName}
	if exercise.UserId != 0 {
		response.UserId = &exercise.UserId
	}
	return response
}

type ExercisesResponse struct {
	Exercises []ExerciseResponse `json:"exercises"`
}

// GetExercises lists the exercises the user can log sets of, sorted by name, ignoring case: the global
// ones, which every user has and nobody can change, and the user's own.
func (h *ExerciseHandler) GetExercises(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	exercises, err := h.service.GetExercises(r.Context(), userId)
	if err != nil {
		httpx.InternalError(w, err)
		return
	}

	exercisesResponse := make([]ExerciseResponse, len(exercises))
	for i, e := range exercises {
		exercisesResponse[i] = toExerciseResponse(e)
	}
	httpx.WriteJSON(w, http.StatusOK, ExercisesResponse{Exercises: exercisesResponse})
}

// CreateExercise creates one of the user's own exercises, under the exercise_id the client sends
// or a new one if it sends none, and responds 201 Created. It never makes a second exercise with
// the same id or name: if the user already has the exercise_id, or the user or a global exercise
// already has the name, ignoring case, nothing is created and that exercise is returned with
// 200 OK. So retrying a create is safe, and a client that created the exercise offline gets back
// the existing one, whose exercise_id it should use in place of its own. An exercise_id belonging
// to another user's exercise is 409 Conflict. A blank exercise_name, or one longer than
// MaxExerciseNameLength characters, is 400 Bad Request.
func (h *ExerciseHandler) CreateExercise(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	var req createExerciseRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	exercise := Exercise{ExerciseId: req.ExerciseId, ExerciseName: req.ExerciseName, UserId: userId}

	stored, created, err := h.service.CreateExercise(r.Context(), exercise)
	switch {
	case errors.Is(err, ErrExerciseNameRequired):
		http.Error(w, "exercise_name is required", http.StatusBadRequest)
		return
	case errors.Is(err, ErrExerciseNameTooLong):
		http.Error(w, fmt.Sprintf("exercise_name must be at most %d characters", MaxExerciseNameLength), http.StatusBadRequest)
		return
	case errors.Is(err, ErrExerciseIdTaken):
		http.Error(w, "exercise_id is already in use", http.StatusConflict)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	status := http.StatusOK
	if created {
		status = http.StatusCreated
	}
	httpx.WriteJSON(w, status, toExerciseResponse(stored))
}

// ModifyExercise renames the user's own exercise with the exercise_id in the path. If they have no such
// exercise it is 404 Not Found, and a global one is 403 Forbidden. A name another of their exercises or
// a global one has, ignoring case, is 409 Conflict. A blank exercise_name, or one longer than
// MaxExerciseNameLength characters, is 400 Bad Request.
func (h *ExerciseHandler) ModifyExercise(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	exerciseId, err := uuid.Parse(r.PathValue("exerciseId"))
	if err != nil {
		http.Error(w, "Invalid exercise_id", http.StatusBadRequest)
		return
	}

	var req modifyExerciseRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	exercise := Exercise{ExerciseName: req.ExerciseName, ExerciseId: exerciseId, UserId: userId}

	modifiedExercise, err := h.service.ModifyExercise(r.Context(), exercise)
	switch {
	case errors.Is(err, ErrExerciseNameRequired):
		http.Error(w, "exercise_name is required", http.StatusBadRequest)
		return
	case errors.Is(err, ErrExerciseNameTooLong):
		http.Error(w, fmt.Sprintf("exercise_name must be at most %d characters", MaxExerciseNameLength), http.StatusBadRequest)
		return
	case errors.Is(err, ErrExerciseAlreadyExists):
		http.Error(w, "Exercise already exists", http.StatusConflict)
		return
	case errors.Is(err, ErrExerciseNotFound):
		http.Error(w, "Exercise not found", http.StatusNotFound)
		return
	case errors.Is(err, ErrCannotModifyGlobalExercise):
		http.Error(w, "Cannot modify a global exercise", http.StatusForbidden)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	httpx.WriteJSON(w, http.StatusOK, toExerciseResponse(modifiedExercise))
}

// DeleteExercise deletes the user's own exercise with the exercise_id in the path and responds
// 204 No Content, also if there was nothing to delete. Workouts logged with it keep it. A global
// exercise is 403 Forbidden.
func (h *ExerciseHandler) DeleteExercise(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	exerciseId, err := uuid.Parse(r.PathValue("exerciseId"))
	if err != nil {
		http.Error(w, "Invalid exercise_id", http.StatusBadRequest)
		return
	}

	err = h.service.DeleteExercise(r.Context(), userId, exerciseId)
	switch {
	case errors.Is(err, ErrCannotModifyGlobalExercise):
		http.Error(w, "Cannot delete a global exercise", http.StatusForbidden)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}
