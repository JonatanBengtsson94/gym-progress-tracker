package workout_test

import (
	"context"
	"errors"
	"reflect"
	"strings"
	"testing"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/set"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/template"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/testutil"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/workout"
)

type mockWorkoutRepository struct {
	getWorkoutFunc    func(ctx context.Context, workoutId uuid.UUID) (workout.Workout, error)
	getWorkoutsFunc   func(ctx context.Context, filter workout.Filter) ([]workout.Workout, error)
	putWorkoutFunc    func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error)
	deleteWorkoutFunc func(ctx context.Context, userId uint32, workoutId uuid.UUID) error
}

func (m *mockWorkoutRepository) GetWorkoutByWorkoutId(ctx context.Context, workoutId uuid.UUID) (workout.Workout, error) {
	return m.getWorkoutFunc(ctx, workoutId)
}

func (m *mockWorkoutRepository) GetWorkouts(ctx context.Context, filter workout.Filter) ([]workout.Workout, error) {
	return m.getWorkoutsFunc(ctx, filter)
}

func (m *mockWorkoutRepository) PutWorkout(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
	return m.putWorkoutFunc(ctx, userId, w)
}

func (m *mockWorkoutRepository) DeleteWorkout(ctx context.Context, userId uint32, workoutId uuid.UUID) error {
	return m.deleteWorkoutFunc(ctx, userId, workoutId)
}

func TestWorkoutService_GetWorkout(t *testing.T) {
	ctx := t.Context()
	const wantUserId = 1
	wantWorkoutId := testutil.Id(42)
	expected := workout.Workout{
		WorkoutId:   wantWorkoutId,
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{UserId: wantUserId, TemplateName: "Push Day"},
		Sets: []set.Set{
			{Reps: 8, WeightGrams: 60000},
		},
	}

	var gotWorkoutId uuid.UUID
	repo := &mockWorkoutRepository{
		getWorkoutFunc: func(ctx context.Context, workoutId uuid.UUID) (workout.Workout, error) {
			gotWorkoutId = workoutId
			return expected, nil
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	got, err := service.GetWorkout(ctx, wantUserId, wantWorkoutId)
	if err != nil {
		t.Fatalf("GetWorkout returned error: %v", err)
	}

	if gotWorkoutId != wantWorkoutId {
		t.Errorf("expected repo to receive workoutId %v, got %v", wantWorkoutId, gotWorkoutId)
	}

	if got.WorkoutId != expected.WorkoutId || got.Template.TemplateName != expected.Template.TemplateName || len(got.Sets) != len(expected.Sets) {
		t.Errorf("GetWorkout() = %+v, want %+v", got, expected)
	}
}

func validWorkout() workout.Workout {
	return workout.Workout{
		StartedAt:   time.Date(2024, 1, 15, 9, 0, 0, 0, time.UTC),
		CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC),
		Template:    template.Template{TemplateId: testutil.Id(1)},
		Sets:        []set.Set{{Reps: 8, WeightGrams: 60000}},
	}
}

func TestWorkoutService_GetWorkout_RepoError(t *testing.T) {
	ctx := t.Context()
	wantErr := workout.ErrWorkoutNotFound

	repo := &mockWorkoutRepository{
		getWorkoutFunc: func(ctx context.Context, workoutId uuid.UUID) (workout.Workout, error) {
			return workout.Workout{}, wantErr
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	_, err := service.GetWorkout(ctx, 1, testutil.Id(42))
	if !errors.Is(err, wantErr) {
		t.Fatalf("Expected error to wrap %v, got %v", wantErr, err)
	}
}

func TestWorkoutService_PutWorkout(t *testing.T) {
	ctx := t.Context()
	const wantUserId = 1
	toPut := validWorkout()
	toPut.WorkoutId = testutil.Id(42)

	for _, created := range []bool{true, false} {
		var gotUserId uint32
		var gotWorkout workout.Workout
		repo := &mockWorkoutRepository{
			putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
				gotUserId = userId
				gotWorkout = w
				return w, created, nil
			},
		}

		service := workout.NewWorkoutService(repo, nil)

		got, gotCreated, err := service.PutWorkout(ctx, wantUserId, toPut)
		if err != nil {
			t.Fatalf("PutWorkout returned error: %v", err)
		}

		if gotUserId != wantUserId {
			t.Errorf("expected repo to receive userId %d, got %d", wantUserId, gotUserId)
		}
		if gotWorkout.WorkoutId != toPut.WorkoutId || gotWorkout.Template != toPut.Template ||
			!gotWorkout.StartedAt.Equal(toPut.StartedAt) || !gotWorkout.CompletedAt.Equal(toPut.CompletedAt) || len(gotWorkout.Sets) != 1 {
			t.Errorf("expected repo to receive %+v unchanged, got %+v", toPut, gotWorkout)
		}
		if got.WorkoutId != toPut.WorkoutId || gotCreated != created {
			t.Errorf("PutWorkout() = %v, created %v, want %v, created %v", got.WorkoutId, gotCreated, toPut.WorkoutId, created)
		}
	}
}

func TestWorkoutService_PutWorkout_TrimsTemplateName(t *testing.T) {
	ctx := t.Context()

	var gotWorkout workout.Workout
	repo := &mockWorkoutRepository{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			gotWorkout = w
			return w, true, nil
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	toPut := validWorkout()
	toPut.WorkoutId = testutil.Id(42)
	toPut.Template = template.Template{TemplateName: "  Leg Day  "}

	if _, _, err := service.PutWorkout(ctx, 1, toPut); err != nil {
		t.Fatalf("PutWorkout returned error: %v", err)
	}

	if gotWorkout.Template.TemplateName != "Leg Day" {
		t.Errorf("expected repo to receive TemplateName %q, got %q", "Leg Day", gotWorkout.Template.TemplateName)
	}
}

func TestWorkoutService_PutWorkout_IgnoresTemplateNameWithTemplateId(t *testing.T) {
	ctx := t.Context()

	repo := &mockWorkoutRepository{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			return w, true, nil
		},
	}

	toPut := validWorkout()
	toPut.WorkoutId = testutil.Id(42)
	toPut.Template.TemplateName = strings.Repeat("a", template.MaxTemplateNameLength+1)

	if _, _, err := workout.NewWorkoutService(repo, nil).PutWorkout(ctx, 1, toPut); err != nil {
		t.Fatalf("PutWorkout returned error: %v", err)
	}
}

func TestWorkoutService_PutWorkout_ValidationErrors(t *testing.T) {
	ctx := t.Context()

	tests := []struct {
		name    string
		modify  func(*workout.Workout)
		wantErr error
	}{
		{"no sets", func(w *workout.Workout) { w.Sets = nil }, workout.ErrSetsRequired},
		{"set with zero reps", func(w *workout.Workout) { w.Sets = []set.Set{{Reps: 8}, {Reps: 0}} }, workout.ErrRepsRequired},
		{"no started at", func(w *workout.Workout) { w.StartedAt = time.Time{} }, workout.ErrStartedAtRequired},
		{"no completed at", func(w *workout.Workout) { w.CompletedAt = time.Time{} }, workout.ErrCompletedAtRequired},
		{"started after completed", func(w *workout.Workout) { w.StartedAt = w.CompletedAt.Add(time.Second) }, workout.ErrStartedAfterCompleted},
		{"new template name too long", func(w *workout.Workout) {
			w.Template = template.Template{TemplateName: strings.Repeat("a", template.MaxTemplateNameLength+1)}
		}, template.ErrTemplateNameTooLong},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			repo := &mockWorkoutRepository{
				putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
					t.Fatal("PutWorkout should not reach the repository for an invalid workout")
					return workout.Workout{}, false, nil
				},
			}

			service := workout.NewWorkoutService(repo, nil)

			toPut := validWorkout()
			toPut.WorkoutId = testutil.Id(42)
			tt.modify(&toPut)

			_, _, err := service.PutWorkout(ctx, 1, toPut)
			if !errors.Is(err, tt.wantErr) {
				t.Fatalf("Expected %v, got %v", tt.wantErr, err)
			}
		})
	}
}

func TestWorkoutService_PutWorkout_RepositoryError(t *testing.T) {
	ctx := t.Context()
	wantErr := workout.ErrWorkoutIdTaken
	repo := &mockWorkoutRepository{
		putWorkoutFunc: func(ctx context.Context, userId uint32, w workout.Workout) (workout.Workout, bool, error) {
			return workout.Workout{}, false, wantErr
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	toPut := validWorkout()
	toPut.WorkoutId = testutil.Id(42)

	_, _, err := service.PutWorkout(ctx, 1, toPut)
	if !errors.Is(err, wantErr) {
		t.Fatalf("Expected %v, got %v", wantErr, err)
	}
}

func TestWorkoutService_GetWorkouts(t *testing.T) {
	ctx := t.Context()
	const wantUserId = 1
	expected := []workout.Workout{
		{WorkoutId: testutil.Id(2), CompletedAt: time.Date(2024, 1, 16, 10, 0, 0, 0, time.UTC), Template: template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day"}},
		{WorkoutId: testutil.Id(1), CompletedAt: time.Date(2024, 1, 15, 10, 0, 0, 0, time.UTC), Template: template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day"}},
	}

	filter := workout.Filter{
		Filter:     listing.Filter{UserIds: []uint32{wantUserId}, Until: new(time.Date(2024, 1, 17, 0, 0, 0, 0, time.UTC)), Limit: new(2)},
		TemplateId: new(testutil.Id(1)),
	}
	var gotFilter workout.Filter
	repo := &mockWorkoutRepository{
		getWorkoutsFunc: func(ctx context.Context, filter workout.Filter) ([]workout.Workout, error) {
			gotFilter = filter
			return expected, nil
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	got, err := service.GetWorkouts(ctx, wantUserId, filter)
	if err != nil {
		t.Fatalf("GetWorkouts returned error: %v", err)
	}

	if !reflect.DeepEqual(gotFilter, filter) {
		t.Errorf("expected repo to receive %+v, got %+v", filter, gotFilter)
	}
	if len(got) != len(expected) || got[0].WorkoutId != testutil.Id(2) || got[1].WorkoutId != testutil.Id(1) {
		t.Errorf("GetWorkouts() = %+v, want %+v (in the repository's order)", got, expected)
	}
}

func TestWorkoutService_GetWorkouts_RepositoryError(t *testing.T) {
	ctx := t.Context()
	wantErr := errors.New("db exploded")
	repo := &mockWorkoutRepository{
		getWorkoutsFunc: func(ctx context.Context, filter workout.Filter) ([]workout.Workout, error) {
			return nil, wantErr
		},
	}

	service := workout.NewWorkoutService(repo, nil)

	_, err := service.GetWorkouts(ctx, 1, workout.Filter{Filter: listing.Filter{UserIds: []uint32{1}}})
	if !errors.Is(err, wantErr) {
		t.Fatalf("Expected %v, got %v", wantErr, err)
	}
}

type mockFriendRepository struct {
	areFriendsFunc func(ctx context.Context, userId uint32, otherId uint32) (bool, error)
}

func (m *mockFriendRepository) AreFriends(ctx context.Context, userId uint32, otherId uint32) (bool, error) {
	return m.areFriendsFunc(ctx, userId, otherId)
}

func TestWorkoutService_GetWorkout_OnlyOfFriends(t *testing.T) {
	dbErr := errors.New("db exploded")
	for name, tt := range map[string]struct {
		areFriends bool
		friendsErr error
		wantErr    error
	}{
		"friend":         {areFriends: true},
		"not a friend":   {areFriends: false, wantErr: workout.ErrWorkoutNotFound},
		"friends failed": {friendsErr: dbErr, wantErr: dbErr},
	} {
		t.Run(name, func(t *testing.T) {
			repo := &mockWorkoutRepository{
				getWorkoutFunc: func(ctx context.Context, workoutId uuid.UUID) (workout.Workout, error) {
					return workout.Workout{WorkoutId: workoutId, Template: template.Template{UserId: 2}}, nil
				},
			}
			friendRepo := &mockFriendRepository{
				areFriendsFunc: func(ctx context.Context, userId uint32, otherId uint32) (bool, error) {
					if userId != 1 || otherId != 2 {
						t.Errorf("expected to check users 1 and 2, got %d and %d", userId, otherId)
					}
					return tt.areFriends, tt.friendsErr
				},
			}

			got, err := workout.NewWorkoutService(repo, friendRepo).GetWorkout(t.Context(), 1, testutil.Id(42))
			if !errors.Is(err, tt.wantErr) {
				t.Fatalf("expected error %v, got %v", tt.wantErr, err)
			}
			if tt.wantErr == nil && got.WorkoutId != testutil.Id(42) {
				t.Errorf("expected the friend's workout, got %+v", got)
			}
			if tt.wantErr != nil && got.WorkoutId != uuid.Nil() {
				t.Errorf("expected no workout with the error, got %+v", got)
			}
		})
	}
}

func TestWorkoutService_GetWorkouts_OnlyOfFriends(t *testing.T) {
	for name, tt := range map[string]struct {
		areFriends bool
		wantErr    error
	}{
		"friend":       {areFriends: true},
		"not a friend": {areFriends: false, wantErr: listing.ErrNotFriends},
	} {
		t.Run(name, func(t *testing.T) {
			repo := &mockWorkoutRepository{
				getWorkoutsFunc: func(ctx context.Context, filter workout.Filter) ([]workout.Workout, error) {
					if tt.wantErr != nil {
						t.Error("the workouts should not be read")
					}
					return []workout.Workout{{WorkoutId: testutil.Id(1)}}, nil
				},
			}
			friendRepo := &mockFriendRepository{
				areFriendsFunc: func(ctx context.Context, userId uint32, otherId uint32) (bool, error) {
					return tt.areFriends, nil
				},
			}

			got, err := workout.NewWorkoutService(repo, friendRepo).GetWorkouts(t.Context(), 1, workout.Filter{Filter: listing.Filter{UserIds: []uint32{2}}})
			if !errors.Is(err, tt.wantErr) {
				t.Fatalf("expected error %v, got %v", tt.wantErr, err)
			}
			if tt.wantErr == nil && len(got) != 1 {
				t.Errorf("expected the friend's workout, got %+v", got)
			}
		})
	}
}

func TestWorkoutService_DeleteWorkout(t *testing.T) {
	wantErr := errors.New("database is down")
	var gotUserId uint32
	var gotWorkoutId uuid.UUID
	repo := &mockWorkoutRepository{
		deleteWorkoutFunc: func(ctx context.Context, userId uint32, workoutId uuid.UUID) error {
			gotUserId, gotWorkoutId = userId, workoutId
			return wantErr
		},
	}

	err := workout.NewWorkoutService(repo, nil).DeleteWorkout(t.Context(), 1, testutil.Id(42))

	if !errors.Is(err, wantErr) {
		t.Errorf("expected the repository's error, got %v", err)
	}
	if gotUserId != 1 || gotWorkoutId != testutil.Id(42) {
		t.Errorf("expected workout %v of user 1 to be deleted, got %v of user %d", testutil.Id(42), gotWorkoutId, gotUserId)
	}
}
