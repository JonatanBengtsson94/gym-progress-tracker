package template

import (
	"context"
	"errors"
	"fmt"
	"net/http"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/httpx"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/identity"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/set"
)

type TemplateService interface {
	GetTemplates(context.Context, uint32) ([]TemplateWithLatestWorkout, error)
	PutTemplate(context.Context, Template) (created bool, err error)
}

type TemplateHandler struct {
	service TemplateService
}

func NewTemplateHandler(service TemplateService) *TemplateHandler {
	return &TemplateHandler{service: service}
}

type putTemplateRequest struct {
	TemplateName string `json:"template_name"`
}

type TemplateResponse struct {
	TemplateId   uuid.UUID `json:"template_id"`
	TemplateName string    `json:"template_name"`
}

type LatestWorkoutResponse struct {
	WorkoutId   uuid.UUID                  `json:"workout_id"`
	StartedAt   time.Time                  `json:"started_at"`
	CompletedAt time.Time                  `json:"completed_at"`
	Exercises   []set.ExerciseSetsResponse `json:"exercises"`
}

type TemplateWithLatestWorkoutResponse struct {
	TemplateId    uuid.UUID              `json:"template_id"`
	TemplateName  string                 `json:"template_name"`
	LatestWorkout *LatestWorkoutResponse `json:"latest_workout"`
}

type TemplatesResponse struct {
	Templates []TemplateWithLatestWorkoutResponse `json:"templates"`
}

func toTemplateWithLatestWorkoutResponse(t TemplateWithLatestWorkout) TemplateWithLatestWorkoutResponse {
	res := TemplateWithLatestWorkoutResponse{TemplateId: t.TemplateId, TemplateName: t.TemplateName}
	if t.LatestWorkout != nil {
		res.LatestWorkout = &LatestWorkoutResponse{
			WorkoutId:   t.LatestWorkout.WorkoutId,
			StartedAt:   t.LatestWorkout.StartedAt,
			CompletedAt: t.LatestWorkout.CompletedAt,
			Exercises:   set.GroupByExercise(t.LatestWorkout.Sets),
		}
	}
	return res
}

// GetTemplates lists the user's templates, each with the latest workout
// logged under it so clients can prefill a new workout from it. Recently
// performed templates come first; a template that has never been used has a
// null latest_workout and is listed after them, by name.

func (h *TemplateHandler) GetTemplates(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	templates, err := h.service.GetTemplates(r.Context(), userId)
	if err != nil {
		httpx.InternalError(w, err)
		return
	}

	templatesResponse := make([]TemplateWithLatestWorkoutResponse, len(templates))
	for i, t := range templates {
		templatesResponse[i] = toTemplateWithLatestWorkoutResponse(t)
	}

	httpx.WriteJSON(w, http.StatusOK, TemplatesResponse{Templates: templatesResponse})
}

// PutTemplate gives the user's template template_id the template_name it is sent, creating the
// template if there is none with that id. A created template gets 201 Created and a renamed one 200
// OK, each with the template, so retrying a put is safe. Another of the user's templates having the
// name, ignoring case, is 409 Conflict, and so is a template_id belonging to another user's template.
// A blank template_name, or one longer than MaxTemplateNameLength characters, is 400 Bad Request.
func (h *TemplateHandler) PutTemplate(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	templateId, err := uuid.Parse(r.PathValue("templateId"))
	if err != nil {
		http.Error(w, "Invalid template_id", http.StatusBadRequest)
		return
	}

	var req putTemplateRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	template := Template{TemplateId: templateId, TemplateName: req.TemplateName, UserId: userId}

	created, err := h.service.PutTemplate(r.Context(), template)
	switch {
	case errors.Is(err, ErrTemplateNameRequired):
		http.Error(w, "template_name is required", http.StatusBadRequest)
		return
	case errors.Is(err, ErrTemplateNameTooLong):
		http.Error(w, fmt.Sprintf("template_name must be at most %d characters", MaxTemplateNameLength), http.StatusBadRequest)
		return
	case errors.Is(err, ErrTemplateNameTaken):
		http.Error(w, "template_name is already in use", http.StatusConflict)
		return
	case errors.Is(err, ErrTemplateIdTaken):
		http.Error(w, "template_id is already in use", http.StatusConflict)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	status := http.StatusOK
	if created {
		status = http.StatusCreated
	}
	httpx.WriteJSON(w, status, TemplateResponse{TemplateId: template.TemplateId, TemplateName: template.TemplateName})
}
