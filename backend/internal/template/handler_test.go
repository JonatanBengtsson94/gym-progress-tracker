package template_test

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/exercise"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/identity"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/set"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
)

type mockTemplateService struct {
	getTemplatesFunc func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error)
	putTemplateFunc  func(ctx context.Context, tmpl template.Template) (bool, error)
}

func (m *mockTemplateService) GetTemplates(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
	return m.getTemplatesFunc(ctx, userId)
}

func (m *mockTemplateService) PutTemplate(ctx context.Context, tmpl template.Template) (bool, error) {
	return m.putTemplateFunc(ctx, tmpl)
}

func newPutTemplateRequest(templateId, body string, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodPut, "/templates/"+templateId, strings.NewReader(body))
	req.SetPathValue("templateId", templateId)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), 1))
	}
	return req
}

func TestTemplateHandler_PutTemplate_Success(t *testing.T) {
	tests := []struct {
		name       string
		created    bool
		wantStatus int
	}{
		{"created", true, http.StatusCreated},
		{"renamed", false, http.StatusOK},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			var got template.Template
			service := &mockTemplateService{
				putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
					got = tmpl
					return tt.created, nil
				},
			}

			rec := httptest.NewRecorder()
			template.NewTemplateHandler(service).PutTemplate(rec, newPutTemplateRequest(testutil.Id(1).String(), `{"template_name":"Pull Day"}`, true))

			res := rec.Result()
			defer res.Body.Close()

			if res.StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, res.StatusCode)
			}
			if ct := res.Header.Get("Content-Type"); ct != "application/json" {
				t.Errorf("Expected Content-Type application/json, got %q", ct)
			}
			want := template.Template{TemplateId: testutil.Id(1), TemplateName: "Pull Day", UserId: 1}
			if got != want {
				t.Errorf("expected service called with %+v, got %+v", want, got)
			}

			var body map[string]any
			if err := json.NewDecoder(res.Body).Decode(&body); err != nil {
				t.Fatalf("Failed to decode response body: %v", err)
			}
			wantBody := map[string]any{
				"template_id":   "00000000-0000-0000-0000-000000000001",
				"template_name": "Pull Day",
			}
			if !reflect.DeepEqual(body, wantBody) {
				t.Errorf("PutTemplate() response = %v, want exactly %v", body, wantBody)
			}
		})
	}
}

func TestTemplateHandler_PutTemplate_RejectedBeforeService(t *testing.T) {
	tests := []struct {
		name          string
		templateId    string
		body          string
		authenticated bool
		wantStatus    int
	}{
		{"unauthenticated", testutil.Id(1).String(), `{"template_name":"Pull Day"}`, false, http.StatusUnauthorized},
		{"numeric template id", "1", `{"template_name":"Pull Day"}`, true, http.StatusBadRequest},
		{"malformed template id", "abc", `{"template_name":"Pull Day"}`, true, http.StatusBadRequest},
		{"malformed body", testutil.Id(1).String(), `not-json`, true, http.StatusBadRequest},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockTemplateService{
				putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
					t.Fatal("PutTemplate should not be called")
					return false, nil
				},
			}

			rec := httptest.NewRecorder()
			template.NewTemplateHandler(service).PutTemplate(rec, newPutTemplateRequest(tt.templateId, tt.body, tt.authenticated))

			if rec.Result().StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, rec.Result().StatusCode)
			}
		})
	}
}

func TestTemplateHandler_PutTemplate_ServiceErrors(t *testing.T) {
	tests := []struct {
		name       string
		err        error
		wantStatus int
	}{
		{"name required", template.ErrTemplateNameRequired, http.StatusBadRequest},
		{"name too long", template.ErrTemplateNameTooLong, http.StatusBadRequest},
		{"name taken", template.ErrTemplateNameTaken, http.StatusConflict},
		{"id taken", template.ErrTemplateIdTaken, http.StatusConflict},
		{"other error", errors.New("db exploded"), http.StatusInternalServerError},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockTemplateService{
				putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
					return false, tt.err
				},
			}

			rec := httptest.NewRecorder()
			template.NewTemplateHandler(service).PutTemplate(rec, newPutTemplateRequest(testutil.Id(1).String(), `{"template_name":"Pull Day"}`, true))

			if rec.Result().StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, rec.Result().StatusCode)
			}
		})
	}
}

func newGetTemplatesRequest(userId uint32, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodGet, "/templates", nil)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), userId))
	}
	return req
}

func TestTemplateHandler_GetTemplates_Success(t *testing.T) {
	startedAt := time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC)
	completedAt := time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC)
	serviceTemplates := []template.TemplateWithLatestWorkout{
		{Template: template.Template{TemplateId: testutil.Id(2), TemplateName: "Pull Day", UserId: 1}},
		{
			Template: template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day", UserId: 1},
			LatestWorkout: &template.LatestWorkout{
				WorkoutId:   testutil.Id(7),
				StartedAt:   startedAt,
				CompletedAt: completedAt,
				Sets: []set.Set{
					{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
					{Exercise: exercise.Exercise{ExerciseId: testutil.Id(2), ExerciseName: "Overhead Press"}, Reps: 10, WeightGrams: 30000},
					{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 6, WeightGrams: 65000},
				},
			},
		},
	}

	var gotUserId uint32
	service := &mockTemplateService{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			gotUserId = userId
			return serviceTemplates, nil
		},
	}

	handler := template.NewTemplateHandler(service)

	rec := httptest.NewRecorder()
	handler.GetTemplates(rec, newGetTemplatesRequest(1, true))

	res := rec.Result()
	defer res.Body.Close()

	if res.StatusCode != http.StatusOK {
		t.Fatalf("Expected status 200, got %d", res.StatusCode)
	}
	if ct := res.Header.Get("Content-Type"); ct != "application/json" {
		t.Errorf("Expected Content-Type application/json, got %q", ct)
	}
	if gotUserId != 1 {
		t.Errorf("expected service to receive userId 1, got %d", gotUserId)
	}

	var body template.TemplatesResponse
	if err := json.NewDecoder(res.Body).Decode(&body); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}
	want := template.TemplatesResponse{Templates: []template.TemplateWithLatestWorkoutResponse{
		{TemplateId: testutil.Id(2), TemplateName: "Pull Day"},
		{
			TemplateId:   testutil.Id(1),
			TemplateName: "Push Day",
			LatestWorkout: &template.LatestWorkoutResponse{
				WorkoutId:   testutil.Id(7),
				StartedAt:   startedAt,
				CompletedAt: completedAt,
				Exercises: []set.ExerciseSetsResponse{
					{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press", Sets: []set.SetResponse{{Reps: 8, WeightGrams: 60000}, {Reps: 6, WeightGrams: 65000}}},
					{ExerciseId: testutil.Id(2), ExerciseName: "Overhead Press", Sets: []set.SetResponse{{Reps: 10, WeightGrams: 30000}}},
				},
			},
		},
	}}
	if !reflect.DeepEqual(body, want) {
		t.Errorf("GetTemplates() response = %+v, want %+v", body, want)
	}
}

func TestTemplateHandler_GetTemplates_ResponseContainsOnlyExpectedFields(t *testing.T) {
	service := &mockTemplateService{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			return []template.TemplateWithLatestWorkout{
				{
					Template: template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day", UserId: 1},
					LatestWorkout: &template.LatestWorkout{
						WorkoutId:   testutil.Id(7),
						StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
						CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
						Sets: []set.Set{
							{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press", UserId: 1}, Reps: 8, WeightGrams: 60000, WorkoutId: testutil.Id(7)},
						},
					},
				},
				{Template: template.Template{TemplateId: testutil.Id(2), TemplateName: "Pull Day", UserId: 1}},
			}, nil
		},
	}

	handler := template.NewTemplateHandler(service)

	rec := httptest.NewRecorder()
	handler.GetTemplates(rec, newGetTemplatesRequest(1, true))

	res := rec.Result()
	defer res.Body.Close()

	var got map[string]any
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	want := map[string]any{
		"templates": []any{
			map[string]any{
				"template_id":   "00000000-0000-0000-0000-000000000001",
				"template_name": "Push Day",
				"latest_workout": map[string]any{
					"workout_id":   "00000000-0000-0000-0000-000000000007",
					"started_at":   "2024-01-15T09:00:00Z",
					"completed_at": "2024-01-15T10:00:00Z",
					"exercises": []any{
						map[string]any{
							"exercise_id":   "00000000-0000-0000-0000-000000000001",
							"exercise_name": "Bench Press",
							"sets": []any{
								map[string]any{"reps": float64(8), "weight_grams": float64(60000)},
							},
						},
					},
				},
			},
			map[string]any{
				"template_id":    "00000000-0000-0000-0000-000000000002",
				"template_name":  "Pull Day",
				"latest_workout": nil,
			},
		},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("GetTemplates() response fields = %v, want exactly %v", got, want)
	}
}

func TestTemplateHandler_GetTemplates_Empty(t *testing.T) {
	service := &mockTemplateService{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			return []template.TemplateWithLatestWorkout{}, nil
		},
	}

	handler := template.NewTemplateHandler(service)

	rec := httptest.NewRecorder()
	handler.GetTemplates(rec, newGetTemplatesRequest(1, true))

	res := rec.Result()
	defer res.Body.Close()

	if res.StatusCode != http.StatusOK {
		t.Fatalf("Expected status 200, got %d", res.StatusCode)
	}

	var got map[string]any
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}
	want := map[string]any{"templates": []any{}}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("GetTemplates() response = %v, want %v", got, want)
	}
}

func TestTemplateHandler_GetTemplates_Unauthorized(t *testing.T) {
	service := &mockTemplateService{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			t.Fatal("GetTemplates should not be called without an authenticated user")
			return nil, nil
		},
	}

	handler := template.NewTemplateHandler(service)

	rec := httptest.NewRecorder()
	handler.GetTemplates(rec, newGetTemplatesRequest(0, false))

	if rec.Result().StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected status 401, got %d", rec.Result().StatusCode)
	}
}

func TestTemplateHandler_GetTemplates_ServiceError(t *testing.T) {
	service := &mockTemplateService{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			return nil, errors.New("db exploded")
		},
	}

	handler := template.NewTemplateHandler(service)

	rec := httptest.NewRecorder()
	handler.GetTemplates(rec, newGetTemplatesRequest(1, true))

	if rec.Result().StatusCode != http.StatusInternalServerError {
		t.Fatalf("Expected status 500, got %d", rec.Result().StatusCode)
	}
}
