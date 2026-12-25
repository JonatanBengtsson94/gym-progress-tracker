package workout_test

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"net/url"
	"reflect"
	"strings"
	"testing"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/exercise"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/identity"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/testutil"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/workout"
)

type mockWorkoutService struct {
	getWorkoutFunc    func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error)
	getWorkoutsFunc   func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error)
	getByTemplateFunc func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error)
	putWorkoutFunc    func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error)
	deleteWorkoutFunc func(ctx context.Context, userId uint32, workoutId uuid.UUID) error
}

func (m *mockWorkoutService) GetWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
	return m.getWorkoutFunc(ctx, userId, workoutId)
}

func (m *mockWorkoutService) GetWorkouts(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
	return m.getWorkoutsFunc(ctx, userId, filter)
}

func (m *mockWorkoutService) GetWorkoutsByTemplate(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
	return m.getByTemplateFunc(ctx, userId, templateId)
}

func (m *mockWorkoutService) PutWorkout(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
	return m.putWorkoutFunc(ctx, userId, w)
}

func (m *mockWorkoutService) DeleteWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) error {
	return m.deleteWorkoutFunc(ctx, userId, workoutId)
}

func newGetWorkoutRequest(userId uint32, workoutId string, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodGet, "/workouts/"+workoutId, nil)
	req.SetPathValue("workoutId", workoutId)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), userId))
	}
	return req
}

func TestWorkoutHandler_GetWorkout_Success(t *testing.T) {
	serviceWorkout := workout.Workout{
		WorkoutId:   testutil.Id(1),
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day"},
		Sets: []set.Set{
			{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
		},
	}

	var gotUserId uint32
	var gotWorkoutId uuid.UUID
	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			gotUserId = userId
			gotWorkoutId = workoutId
			return serviceWorkout, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, testutil.Id(1).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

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
	if gotWorkoutId != testutil.Id(1) {
		t.Errorf("expected service to receive workoutId 1, got %v", gotWorkoutId)
	}

	var got workout.WorkoutResponse
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if got.WorkoutId != testutil.Id(1) || got.TemplateName != "Push Day" || !got.CompletedAt.Equal(serviceWorkout.CompletedAt) {
		t.Errorf("GetWorkout() = %+v", got)
	}
	if len(got.Exercises) != 1 {
		t.Fatalf("expected 1 exercise, got %d: %+v", len(got.Exercises), got.Exercises)
	}
	gotExercise := got.Exercises[0]
	if gotExercise.ExerciseId != testutil.Id(1) || gotExercise.ExerciseName != "Bench Press" {
		t.Errorf("GetWorkout() exercise = %+v", gotExercise)
	}
	if len(gotExercise.Sets) != 1 || gotExercise.Sets[0].Reps != 8 || gotExercise.Sets[0].WeightGrams != 60000 {
		t.Errorf("GetWorkout() sets = %+v", gotExercise.Sets)
	}
}

func TestWorkoutHandler_GetWorkout_ResponseContainsOnlyExpectedFields(t *testing.T) {
	serviceWorkout := workout.Workout{
		WorkoutId:   testutil.Id(1),
		StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day", UserId: 99},
		Sets: []set.Set{
			{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
		},
	}

	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			return serviceWorkout, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, testutil.Id(1).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	res := rec.Result()
	defer res.Body.Close()

	var got map[string]any
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	completedAtJSON, err := json.Marshal(serviceWorkout.CompletedAt)
	if err != nil {
		t.Fatalf("Failed to marshal CompletedAt: %v", err)
	}
	var wantCompletedAt string
	if err := json.Unmarshal(completedAtJSON, &wantCompletedAt); err != nil {
		t.Fatalf("Failed to unmarshal CompletedAt: %v", err)
	}

	want := map[string]any{
		"workout_id":    "00000000-0000-0000-0000-000000000001",
		"user_id":       99.0,
		"template_id":   "00000000-0000-0000-0000-000000000001",
		"template_name": "Push Day",
		"started_at":    "2024-01-15T09:00:00Z",
		"completed_at":  wantCompletedAt,
		"exercises": []any{
			map[string]any{
				"exercise_id":   "00000000-0000-0000-0000-000000000001",
				"exercise_name": "Bench Press",
				"sets": []any{
					map[string]any{
						"reps":         float64(8),
						"weight_grams": float64(60000),
					},
				},
			},
		},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("GetWorkout() response fields = %v, want exactly %v", got, want)
	}
}

func TestWorkoutHandler_GetWorkout_GroupsSetsByExercise(t *testing.T) {
	benchPress := exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}
	squat := exercise.Exercise{ExerciseId: testutil.Id(2), ExerciseName: "Squat"}

	serviceWorkout := workout.Workout{
		WorkoutId:   testutil.Id(1),
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day"},
		Sets: []set.Set{
			{Exercise: benchPress, Reps: 8, WeightGrams: 60000},
			{Exercise: squat, Reps: 5, WeightGrams: 100000},
			// Returning to an earlier exercise joins its existing group.
			{Exercise: benchPress, Reps: 6, WeightGrams: 65000},
		},
	}

	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			return serviceWorkout, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, testutil.Id(1).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	res := rec.Result()
	defer res.Body.Close()

	var got workout.WorkoutResponse
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if len(got.Exercises) != 2 {
		t.Fatalf("expected 2 exercise groups, got %d: %+v", len(got.Exercises), got.Exercises)
	}

	// Groups keep the order the exercises first appear in.
	if got.Exercises[0].ExerciseId != testutil.Id(1) || got.Exercises[1].ExerciseId != testutil.Id(2) {
		t.Errorf("unexpected exercise order: %+v", got.Exercises)
	}

	if len(got.Exercises[0].Sets) != 2 {
		t.Fatalf("expected Bench Press to have 2 sets, got %+v", got.Exercises[0].Sets)
	}
	if got.Exercises[0].Sets[0].Reps != 8 || got.Exercises[0].Sets[1].Reps != 6 {
		t.Errorf("expected Bench Press sets in original order, got %+v", got.Exercises[0].Sets)
	}
	if len(got.Exercises[1].Sets) != 1 || got.Exercises[1].Sets[0].Reps != 5 {
		t.Errorf("expected Squat to have one 5-rep set, got %+v", got.Exercises[1].Sets)
	}
}

func TestWorkoutHandler_GetWorkout_Unauthorized(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			t.Fatal("GetWorkout should not be called without an authenticated user")
			return workout.Workout{}, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(0, testutil.Id(1).String(), false)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected status 401, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkout_InvalidWorkoutId(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			t.Fatal("GetWorkout should not be called for a malformed workout_id")
			return workout.Workout{}, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, "not-a-number", true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusBadRequest {
		t.Fatalf("Expected status 400, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkout_NotFound(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			return workout.Workout{}, workout.ErrWorkoutNotFound
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, testutil.Id(999999).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusNotFound {
		t.Fatalf("Expected status 404, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkout_ServiceError(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) (workout.Workout, error) {
			return workout.Workout{}, errors.New("db exploded")
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutRequest(1, testutil.Id(1).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusInternalServerError {
		t.Fatalf("Expected status 500, got %d", rec.Result().StatusCode)
	}
}

func newPutWorkoutRequest(userId uint32, workoutId string, body string, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodPut, "/workouts/"+workoutId, strings.NewReader(body))
	req.SetPathValue("workoutId", workoutId)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), userId))
	}
	return req
}

const putWorkoutBody = `{
	"template_id": "00000000-0000-0000-0000-000000000001",
	"started_at": "2024-01-15T09:00:00Z",
	"completed_at": "2024-01-15T10:00:00Z",
	"exercises": [
		{"exercise_id": "00000000-0000-0000-0000-000000000001", "sets": [{"reps": 8, "weight_grams": 60000}, {"reps": 6, "weight_grams": 65000}]}
	]
}`

func TestWorkoutHandler_PutWorkout(t *testing.T) {
	stored := workout.Workout{
		WorkoutId:   testutil.Id(7),
		StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day"},
		Sets: []set.Set{
			{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
			{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 6, WeightGrams: 65000},
		},
	}

	tests := []struct {
		name       string
		created    bool
		wantStatus int
	}{
		{"new workout", true, http.StatusCreated},
		{"existing workout", false, http.StatusOK},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			var gotUserId uint32
			var gotWorkout workout.Workout
			service := &mockWorkoutService{
				putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
					gotUserId = userId
					gotWorkout = w
					return stored, tt.created, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newPutWorkoutRequest(1, testutil.Id(7).String(), putWorkoutBody, true)
			rec := httptest.NewRecorder()

			handler.PutWorkout(rec, req)

			res := rec.Result()
			defer res.Body.Close()

			if res.StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, res.StatusCode)
			}
			if ct := res.Header.Get("Content-Type"); ct != "application/json" {
				t.Errorf("Expected Content-Type application/json, got %q", ct)
			}
			if gotUserId != 1 {
				t.Errorf("expected service to receive userId 1, got %d", gotUserId)
			}
			if gotWorkout.WorkoutId != testutil.Id(7) || gotWorkout.Template.TemplateId != testutil.Id(1) {
				t.Errorf("expected service to receive workout 7 under template 1, got %+v", gotWorkout)
			}
			if want := time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC); !gotWorkout.StartedAt.Equal(want) {
				t.Errorf("expected service to receive StartedAt %v, got %v", want, gotWorkout.StartedAt)
			}
			if want := time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC); !gotWorkout.CompletedAt.Equal(want) {
				t.Errorf("expected service to receive CompletedAt %v, got %v", want, gotWorkout.CompletedAt)
			}
			if len(gotWorkout.Sets) != 2 || gotWorkout.Sets[0].Reps != 8 || gotWorkout.Sets[1].WeightGrams != 65000 {
				t.Errorf("expected the two sets to reach the service in order, got %+v", gotWorkout.Sets)
			}

			var got workout.WorkoutResponse
			if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
				t.Fatalf("Failed to decode response body: %v", err)
			}
			if got.WorkoutId != testutil.Id(7) || got.TemplateId != testutil.Id(1) || got.TemplateName != "Push Day" {
				t.Errorf("PutWorkout() = %+v", got)
			}
			if len(got.Exercises) != 1 || len(got.Exercises[0].Sets) != 2 {
				t.Errorf("PutWorkout() exercises = %+v", got.Exercises)
			}
		})
	}
}

func TestWorkoutHandler_PutWorkout_PassesTemplateName(t *testing.T) {
	var gotWorkout workout.Workout
	service := &mockWorkoutService{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			gotWorkout = w
			return w, true, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newPutWorkoutRequest(1, testutil.Id(7).String(), `{
		"template_name": "Leg Day",
		"started_at": "2024-01-15T09:00:00Z",
		"completed_at": "2024-01-15T10:00:00Z",
		"exercises": [{"exercise_id": "00000000-0000-0000-0000-000000000002", "sets": [{"reps": 5, "weight_grams": 100000}]}]
	}`, true)
	rec := httptest.NewRecorder()

	handler.PutWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusCreated {
		t.Fatalf("Expected status 201, got %d", rec.Result().StatusCode)
	}
	if gotWorkout.Template.TemplateId != uuid.Nil() || gotWorkout.Template.TemplateName != "Leg Day" {
		t.Errorf("expected service to receive only the template name Leg Day, got %+v", gotWorkout.Template)
	}
}

func TestWorkoutHandler_PutWorkout_PathIdWinsOverBodyId(t *testing.T) {
	var gotWorkout workout.Workout
	service := &mockWorkoutService{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			gotWorkout = w
			return w, false, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	// A client round-tripping a GET response sends workout_id back.
	body := strings.Replace(putWorkoutBody, "{", `{"workout_id": "00000000-0000-0000-0000-000000000009",`, 1)
	req := newPutWorkoutRequest(1, testutil.Id(7).String(), body, true)
	rec := httptest.NewRecorder()

	handler.PutWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusOK {
		t.Fatalf("Expected status 200, got %d", rec.Result().StatusCode)
	}
	if gotWorkout.WorkoutId != testutil.Id(7) {
		t.Errorf("expected the path id 7 to win over the body id, got %v", gotWorkout.WorkoutId)
	}
}

func TestWorkoutHandler_PutWorkout_Unauthorized(t *testing.T) {
	service := &mockWorkoutService{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			t.Fatal("PutWorkout should not be called without an authenticated user")
			return workout.Workout{}, false, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newPutWorkoutRequest(0, testutil.Id(1).String(), putWorkoutBody, false)
	rec := httptest.NewRecorder()

	handler.PutWorkout(rec, req)

	if rec.Result().StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected status 401, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_PutWorkout_InvalidWorkoutId(t *testing.T) {
	for _, workoutId := range []string{"abc", "1", "-1"} {
		t.Run(workoutId, func(t *testing.T) {
			service := &mockWorkoutService{
				putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
					t.Fatal("PutWorkout should not be called for an invalid workout id")
					return workout.Workout{}, false, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newPutWorkoutRequest(1, workoutId, putWorkoutBody, true)
			rec := httptest.NewRecorder()

			handler.PutWorkout(rec, req)

			if rec.Result().StatusCode != http.StatusBadRequest {
				t.Fatalf("Expected status 400, got %d", rec.Result().StatusCode)
			}
		})
	}
}

func TestWorkoutHandler_PutWorkout_InvalidBody(t *testing.T) {
	tests := []struct {
		name string
		body string
	}{
		{"not json", `not json`},
		{"numeric template id", strings.Replace(putWorkoutBody, `"template_id": "00000000-0000-0000-0000-000000000001"`, `"template_id": 1`, 1)},
		{"numeric exercise id", strings.Replace(putWorkoutBody, `"exercise_id": "00000000-0000-0000-0000-000000000001"`, `"exercise_id": 1`, 1)},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockWorkoutService{
				putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
					t.Fatal("PutWorkout should not be called for an invalid body")
					return workout.Workout{}, false, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newPutWorkoutRequest(1, testutil.Id(1).String(), tt.body, true)
			rec := httptest.NewRecorder()

			handler.PutWorkout(rec, req)

			if rec.Result().StatusCode != http.StatusBadRequest {
				t.Fatalf("Expected status 400, got %d", rec.Result().StatusCode)
			}
		})
	}
}

func TestWorkoutHandler_PutWorkout_ServiceErrors(t *testing.T) {
	tests := []struct {
		name       string
		serviceErr error
		wantStatus int
	}{
		{"no sets", workout.ErrSetsRequired, http.StatusBadRequest},
		{"zero reps", workout.ErrRepsRequired, http.StatusBadRequest},
		{"weight out of range", workout.ErrWeightGramsOutOfRange, http.StatusBadRequest},
		{"missing started at", workout.ErrStartedAtRequired, http.StatusBadRequest},
		{"missing completed at", workout.ErrCompletedAtRequired, http.StatusBadRequest},
		{"started after completed", workout.ErrStartedAfterCompleted, http.StatusBadRequest},
		{"missing template", template.ErrTemplateNameRequired, http.StatusBadRequest},
		{"template name too long", template.ErrTemplateNameTooLong, http.StatusBadRequest},
		{"unknown exercise", workout.ErrExerciseNotFound, http.StatusBadRequest},
		{"unknown template", workout.ErrTemplateNotFound, http.StatusNotFound},
		{"duplicate template name", template.ErrTemplateAlreadyExists, http.StatusConflict},
		{"workout id taken", workout.ErrWorkoutIdTaken, http.StatusConflict},
		{"unexpected error", errors.New("db exploded"), http.StatusInternalServerError},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockWorkoutService{
				putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
					return workout.Workout{}, false, tt.serviceErr
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newPutWorkoutRequest(1, testutil.Id(1).String(), putWorkoutBody, true)
			rec := httptest.NewRecorder()

			handler.PutWorkout(rec, req)

			if rec.Result().StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, rec.Result().StatusCode)
			}
		})
	}
}

func newGetWorkoutsRequest(userId uint32, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodGet, "/workouts", nil)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), userId))
	}
	return req
}

func TestWorkoutHandler_GetWorkouts_Success(t *testing.T) {
	newest := time.Date(2024, 1, 16, 10, 0, 0, 0, time.UTC)
	oldest := time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC)
	serviceWorkouts := []workout.Workout{
		{WorkoutId: testutil.Id(2), CompletedAt: newest, Template: template.Template{TemplateId: testutil.Id(5), TemplateName: "Pull Day"}},
		{WorkoutId: testutil.Id(1), CompletedAt: oldest, Template: template.Template{TemplateId: testutil.Id(3), TemplateName: "Push Day"}},
	}

	var gotUserId uint32
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			gotUserId = userId
			return serviceWorkouts, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsRequest(1, true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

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

	var got workout.WorkoutsResponse
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if len(got.Workouts) != 2 {
		t.Fatalf("expected 2 workouts, got %d: %+v", len(got.Workouts), got.Workouts)
	}
	first, second := got.Workouts[0], got.Workouts[1]
	if first.WorkoutId != testutil.Id(2) || first.TemplateId != testutil.Id(5) || first.TemplateName != "Pull Day" || !first.CompletedAt.Equal(newest) {
		t.Errorf("unexpected first workout: %+v", first)
	}
	if second.WorkoutId != testutil.Id(1) || second.TemplateId != testutil.Id(3) || second.TemplateName != "Push Day" || !second.CompletedAt.Equal(oldest) {
		t.Errorf("unexpected second workout: %+v", second)
	}
}

func TestWorkoutHandler_GetWorkouts_ResponseContainsOnlyExpectedFields(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			return []workout.Workout{{
				WorkoutId:   testutil.Id(1),
				StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
				CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
				Template:    template.Template{TemplateId: testutil.Id(3), TemplateName: "Push Day", UserId: 99},
				Sets: []set.Set{
					{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
				},
			}}, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsRequest(1, true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	res := rec.Result()
	defer res.Body.Close()

	var got map[string][]map[string]any
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if len(got) != 1 {
		t.Fatalf("Expected the envelope to contain only \"workouts\", got %v", got)
	}
	workouts := got["workouts"]
	if len(workouts) != 1 {
		t.Fatalf("Expected 1 workout, got %d", len(workouts))
	}

	want := map[string]any{
		"workout_id":    "00000000-0000-0000-0000-000000000001",
		"user_id":       99.0,
		"template_id":   "00000000-0000-0000-0000-000000000003",
		"template_name": "Push Day",
		"started_at":    "2024-01-15T09:00:00Z",
		"completed_at":  "2024-01-15T10:00:00Z",
		"exercises": []any{map[string]any{
			"exercise_id":   "00000000-0000-0000-0000-000000000001",
			"exercise_name": "Bench Press",
			"sets":          []any{map[string]any{"reps": 8.0, "weight_grams": 60000.0}},
		}},
	}
	if !reflect.DeepEqual(workouts[0], want) {
		t.Errorf("GetWorkouts() response fields = %v, want exactly %v", workouts[0], want)
	}
}

func TestWorkoutHandler_GetWorkouts_EmptyListIsEmptyArray(t *testing.T) {
	for name, serviceResult := range map[string][]workout.Workout{
		"nil":   nil,
		"empty": {},
	} {
		t.Run(name, func(t *testing.T) {
			service := &mockWorkoutService{
				getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
					return serviceResult, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newGetWorkoutsRequest(1, true)
			rec := httptest.NewRecorder()

			handler.GetWorkouts(rec, req)

			var got map[string]any
			if err := json.NewDecoder(rec.Result().Body).Decode(&got); err != nil {
				t.Fatalf("Failed to decode response body: %v", err)
			}

			workouts, ok := got["workouts"].([]any)
			if !ok || len(workouts) != 0 {
				t.Errorf("Expected \"workouts\" to be an empty array, got %#v", got["workouts"])
			}
		})
	}
}

func TestWorkoutHandler_GetWorkouts_Unauthorized(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			t.Fatal("GetWorkouts should not be called without an authenticated user")
			return nil, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsRequest(0, false)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	if rec.Result().StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected status 401, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkouts_ServiceError(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			return nil, errors.New("db exploded")
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsRequest(1, true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	if rec.Result().StatusCode != http.StatusInternalServerError {
		t.Fatalf("Expected status 500, got %d", rec.Result().StatusCode)
	}
}

func newGetWorkoutsByTemplateRequest(userId uint32, templateId string, authenticated bool) *http.Request {
	req := httptest.NewRequest(http.MethodGet, "/workouts?template_id="+url.QueryEscape(templateId), nil)
	if authenticated {
		req = req.WithContext(identity.ContextWithUserId(req.Context(), userId))
	}
	return req
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_Success(t *testing.T) {
	newest := time.Date(2024, 1, 16, 10, 0, 0, 0, time.UTC)
	oldest := time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC)
	serviceWorkouts := []workout.Workout{
		{WorkoutId: testutil.Id(2), CompletedAt: newest, Template: template.Template{TemplateId: testutil.Id(3), TemplateName: "Push Day"}},
		{WorkoutId: testutil.Id(1), CompletedAt: oldest, Template: template.Template{TemplateId: testutil.Id(3), TemplateName: "Push Day"}},
	}

	var gotUserId uint32
	var gotTemplateId uuid.UUID
	service := &mockWorkoutService{
		getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
			gotUserId, gotTemplateId = userId, templateId
			return serviceWorkouts, nil
		},
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			t.Fatal("GetWorkouts should not be called when filtering by template")
			return nil, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsByTemplateRequest(1, testutil.Id(3).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	res := rec.Result()
	defer res.Body.Close()

	if res.StatusCode != http.StatusOK {
		t.Fatalf("Expected status 200, got %d", res.StatusCode)
	}
	if ct := res.Header.Get("Content-Type"); ct != "application/json" {
		t.Errorf("Expected Content-Type application/json, got %q", ct)
	}
	if gotUserId != 1 || gotTemplateId != testutil.Id(3) {
		t.Errorf("expected service to receive userId 1 and templateId 3, got %d and %v", gotUserId, gotTemplateId)
	}

	var got workout.WorkoutsResponse
	if err := json.NewDecoder(res.Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if len(got.Workouts) != 2 {
		t.Fatalf("expected 2 workouts, got %d: %+v", len(got.Workouts), got.Workouts)
	}
	first, second := got.Workouts[0], got.Workouts[1]
	if first.WorkoutId != testutil.Id(2) || first.TemplateId != testutil.Id(3) || first.TemplateName != "Push Day" || !first.CompletedAt.Equal(newest) {
		t.Errorf("unexpected first workout: %+v", first)
	}
	if second.WorkoutId != testutil.Id(1) || second.TemplateId != testutil.Id(3) || second.TemplateName != "Push Day" || !second.CompletedAt.Equal(oldest) {
		t.Errorf("unexpected second workout: %+v", second)
	}
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_ResponseContainsOnlyExpectedFields(t *testing.T) {
	service := &mockWorkoutService{
		getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
			return []workout.Workout{{
				WorkoutId:   testutil.Id(1),
				StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
				CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
				Template:    template.Template{TemplateId: testutil.Id(3), TemplateName: "Push Day", UserId: 99},
				Sets: []set.Set{
					{Exercise: exercise.Exercise{ExerciseId: testutil.Id(1), ExerciseName: "Bench Press"}, Reps: 8, WeightGrams: 60000},
				},
			}}, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsByTemplateRequest(1, testutil.Id(3).String(), true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	var got map[string][]map[string]any
	if err := json.NewDecoder(rec.Result().Body).Decode(&got); err != nil {
		t.Fatalf("Failed to decode response body: %v", err)
	}

	if len(got) != 1 || len(got["workouts"]) != 1 {
		t.Fatalf("Expected an envelope with exactly one workout, got %v", got)
	}

	want := map[string]any{
		"workout_id":    "00000000-0000-0000-0000-000000000001",
		"user_id":       99.0,
		"template_id":   "00000000-0000-0000-0000-000000000003",
		"template_name": "Push Day",
		"started_at":    "2024-01-15T09:00:00Z",
		"completed_at":  "2024-01-15T10:00:00Z",
		"exercises": []any{map[string]any{
			"exercise_id":   "00000000-0000-0000-0000-000000000001",
			"exercise_name": "Bench Press",
			"sets":          []any{map[string]any{"reps": 8.0, "weight_grams": 60000.0}},
		}},
	}
	if !reflect.DeepEqual(got["workouts"][0], want) {
		t.Errorf("GetWorkouts() response fields = %v, want exactly %v", got["workouts"][0], want)
	}
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_EmptyListIsEmptyArray(t *testing.T) {
	for name, serviceResult := range map[string][]workout.Workout{
		"nil":   nil,
		"empty": {},
	} {
		t.Run(name, func(t *testing.T) {
			service := &mockWorkoutService{
				getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
					return serviceResult, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newGetWorkoutsByTemplateRequest(1, testutil.Id(3).String(), true)
			rec := httptest.NewRecorder()

			handler.GetWorkouts(rec, req)

			if rec.Result().StatusCode != http.StatusOK {
				t.Fatalf("Expected status 200, got %d", rec.Result().StatusCode)
			}

			var got map[string]any
			if err := json.NewDecoder(rec.Result().Body).Decode(&got); err != nil {
				t.Fatalf("Failed to decode response body: %v", err)
			}

			workouts, ok := got["workouts"].([]any)
			if !ok || len(workouts) != 0 {
				t.Errorf("Expected \"workouts\" to be an empty array, got %#v", got["workouts"])
			}
		})
	}
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_Unauthorized(t *testing.T) {
	service := &mockWorkoutService{
		getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
			t.Fatal("GetWorkoutsByTemplate should not be called without an authenticated user")
			return nil, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsByTemplateRequest(0, testutil.Id(3).String(), false)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	if rec.Result().StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected status 401, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_InvalidTemplateId(t *testing.T) {
	for _, templateId := range []string{"abc", "1", ""} {
		t.Run(templateId, func(t *testing.T) {
			service := &mockWorkoutService{
				getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
					t.Fatal("GetWorkoutsByTemplate should not be called with an invalid template id")
					return nil, nil
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newGetWorkoutsByTemplateRequest(1, templateId, true)
			rec := httptest.NewRecorder()

			handler.GetWorkouts(rec, req)

			if rec.Result().StatusCode != http.StatusBadRequest {
				t.Fatalf("Expected status 400, got %d", rec.Result().StatusCode)
			}
		})
	}
}

func TestWorkoutHandler_GetWorkouts_ByTemplate_ServiceErrors(t *testing.T) {
	tests := []struct {
		name       string
		err        error
		wantStatus int
	}{
		{"template not found", workout.ErrTemplateNotFound, http.StatusNotFound},
		{"wrapped template not found", fmt.Errorf("lookup: %w", workout.ErrTemplateNotFound), http.StatusNotFound},
		{"unexpected", errors.New("db exploded"), http.StatusInternalServerError},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			service := &mockWorkoutService{
				getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
					return nil, tt.err
				},
			}

			handler := workout.NewWorkoutHandler(service)

			req := newGetWorkoutsByTemplateRequest(1, testutil.Id(3).String(), true)
			rec := httptest.NewRecorder()

			handler.GetWorkouts(rec, req)

			if rec.Result().StatusCode != tt.wantStatus {
				t.Fatalf("Expected status %d, got %d", tt.wantStatus, rec.Result().StatusCode)
			}
		})
	}
}

func TestWorkoutHandler_GetWorkouts_WithoutTemplateIdIsUnfiltered(t *testing.T) {
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			return nil, nil
		},
		getByTemplateFunc: func(ctx context.Context, userId uint32, templateId uuid.UUID) ([]workout.Workout, error) {
			t.Fatal("GetWorkoutsByTemplate should not be called without a template_id")
			return nil, nil
		},
	}

	handler := workout.NewWorkoutHandler(service)

	req := newGetWorkoutsRequest(1, true)
	rec := httptest.NewRecorder()

	handler.GetWorkouts(rec, req)

	if rec.Result().StatusCode != http.StatusOK {
		t.Fatalf("Expected status 200, got %d", rec.Result().StatusCode)
	}
}

func TestWorkoutHandler_GetWorkouts_Filter(t *testing.T) {
	until := time.Date(2024, 1, 16, 10, 0, 0, 0, time.UTC)
	want := listing.Filter{UserIds: []uint32{2, 3}, Until: &until, Limit: new(30)}
	var got listing.Filter
	service := &mockWorkoutService{
		getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
			got = filter
			return nil, nil
		},
	}
	req := httptest.NewRequest(http.MethodGet, "/workouts?user_id=2&user_id=3&until=2024-01-16T10:00:00Z&limit=30", nil)
	rec := httptest.NewRecorder()

	workout.NewWorkoutHandler(service).GetWorkouts(rec, req.WithContext(identity.ContextWithUserId(req.Context(), 1)))

	if rec.Code != http.StatusOK {
		t.Fatalf("expected status 200, got %d", rec.Code)
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("expected service to receive %+v, got %+v", want, got)
	}
}

func TestWorkoutHandler_GetWorkouts_FilterErrors(t *testing.T) {
	for name, tt := range map[string]struct {
		query      string
		err        error
		wantStatus int
	}{
		"not friends":  {"user_id=2", listing.ErrNotFriends, http.StatusForbidden},
		"invalid user": {"user_id=abc", nil, http.StatusBadRequest},
	} {
		t.Run(name, func(t *testing.T) {
			service := &mockWorkoutService{
				getWorkoutsFunc: func(ctx context.Context, userId uint32, filter listing.Filter) ([]workout.Workout, error) {
					return nil, tt.err
				},
			}
			req := httptest.NewRequest(http.MethodGet, "/workouts?"+tt.query, nil)
			rec := httptest.NewRecorder()

			workout.NewWorkoutHandler(service).GetWorkouts(rec, req.WithContext(identity.ContextWithUserId(req.Context(), 1)))

			if rec.Code != tt.wantStatus {
				t.Errorf("expected status %d, got %d", tt.wantStatus, rec.Code)
			}
		})
	}
}

func TestWorkoutHandler_DeleteWorkout(t *testing.T) {
	tests := []struct {
		name          string
		workoutId     string
		authenticated bool
		serviceErr    error
		wantStatus    int
		wantCalled    bool
	}{
		{"deleted", testutil.Id(1).String(), true, nil, http.StatusNoContent, true},
		{"not logged in", testutil.Id(1).String(), false, nil, http.StatusUnauthorized, false},
		{"invalid id", "abc", true, nil, http.StatusBadRequest, false},
		{"service error", testutil.Id(1).String(), true, errors.New("database is down"), http.StatusInternalServerError, true},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			called := false
			service := &mockWorkoutService{
				deleteWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) error {
					called = true
					if userId != 7 || workoutId != testutil.Id(1) {
						t.Errorf("expected workout %v of user 7, got %v of user %d", testutil.Id(1), workoutId, userId)
					}
					return tt.serviceErr
				},
			}
			req := httptest.NewRequest(http.MethodDelete, "/workouts/"+tt.workoutId, nil)
			req.SetPathValue("workoutId", tt.workoutId)
			if tt.authenticated {
				req = req.WithContext(identity.ContextWithUserId(req.Context(), 7))
			}
			rec := httptest.NewRecorder()

			workout.NewWorkoutHandler(service).DeleteWorkout(rec, req)

			if rec.Code != tt.wantStatus {
				t.Errorf("expected status %d, got %d", tt.wantStatus, rec.Code)
			}
			if called != tt.wantCalled {
				t.Errorf("expected service called to be %v, got %v", tt.wantCalled, called)
			}
		})
	}
}
