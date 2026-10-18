package template_test

import (
	"context"
	"errors"
	"log"
	"os"
	"path/filepath"
	"testing"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

var testPool *pgxpool.Pool

// The ids of the global exercises the seeded workouts use.
var benchPressId, dumbbellBenchPressId uuid.UUID

func TestMain(m *testing.M) {
	ctx := context.Background()

	pool, teardown, err := testutil.StartPostgres(
		ctx,
		filepath.Join("..", "..", "..", "database", "migrations", "*.sql"),
		filepath.Join("testdata", "seed.sql"),
	)
	if err != nil {
		log.Fatalf("failed to set up test database: %v", err)
	}
	testPool = pool

	if benchPressId, err = testutil.GlobalExerciseId(ctx, pool, "Bench Press (Barbell)"); err != nil {
		log.Fatal(err)
	}
	if dumbbellBenchPressId, err = testutil.GlobalExerciseId(ctx, pool, "Bench Press (Dumbbell)"); err != nil {
		log.Fatal(err)
	}

	code := m.Run()

	teardown()
	os.Exit(code)
}

// storedName is the name of template templateId, or "" when there is none.
func storedName(t *testing.T, templateId uuid.UUID) string {
	t.Helper()
	var name string
	err := testPool.QueryRow(t.Context(), `SELECT template_name FROM templates WHERE template_id = $1`, templateId).Scan(&name)
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		t.Fatalf("failed to query template %v: %v", templateId, err)
	}
	return name
}

func TestTemplateRepository_PutTemplate_Creates(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	toCreate := template.Template{TemplateId: uuid.NewV7(), TemplateName: "Pull Day", UserId: 1}
	created, err := repo.PutTemplate(ctx, toCreate)
	if err != nil {
		t.Fatalf("PutTemplate returned error: %v", err)
	}
	if !created {
		t.Error("expected PutTemplate to report the template as created")
	}
	if got := storedName(t, toCreate.TemplateId); got != "Pull Day" {
		t.Errorf("expected Pull Day to be stored, got %q", got)
	}
}

func TestTemplateRepository_PutTemplate_Renames(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	templateId := uuid.NewV7()
	if _, err := repo.PutTemplate(ctx, template.Template{TemplateId: templateId, TemplateName: "rename me", UserId: 1}); err != nil {
		t.Fatalf("PutTemplate returned error: %v", err)
	}

	// Changing only the case of its own name, or putting the same name again, is a rename too.
	for _, name := range []string{"Rename Me", "Rename Me", "Renamed"} {
		created, err := repo.PutTemplate(ctx, template.Template{TemplateId: templateId, TemplateName: name, UserId: 1})
		if err != nil {
			t.Fatalf("put %q: PutTemplate returned error: %v", name, err)
		}
		if created {
			t.Errorf("put %q: expected PutTemplate to report a rename", name)
		}
		if got := storedName(t, templateId); got != name {
			t.Errorf("put %q: expected the template to be named %q, got %q", name, name, got)
		}
	}
}

func TestTemplateRepository_PutTemplate_NameTaken(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	existingId := uuid.NewV7()
	if _, err := repo.PutTemplate(ctx, template.Template{TemplateId: existingId, TemplateName: "Not Yet Taken", UserId: 1}); err != nil {
		t.Fatalf("PutTemplate returned error: %v", err)
	}

	// "Custom Test Template" is seeded for user 1.
	tests := []struct {
		name       string
		templateId uuid.UUID
	}{
		{"new template", uuid.NewV7()},
		{"existing template", existingId},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			_, err := repo.PutTemplate(ctx, template.Template{TemplateId: tt.templateId, TemplateName: "custom test template", UserId: 1})
			if !errors.Is(err, template.ErrTemplateNameTaken) {
				t.Fatalf("Expected ErrTemplateNameTaken, got %v", err)
			}
		})
	}
	if got := storedName(t, existingId); got != "Not Yet Taken" {
		t.Errorf("expected the existing template to keep its name, got %q", got)
	}
}

func TestTemplateRepository_PutTemplate_IdOfAnotherUsersTemplate(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	// Template 101 is seeded for user 3 as "push Day".
	_, err := repo.PutTemplate(ctx, template.Template{TemplateId: testutil.Id(101), TemplateName: "Hijacked", UserId: 1})
	if !errors.Is(err, template.ErrTemplateIdTaken) {
		t.Fatalf("Expected ErrTemplateIdTaken, got %v", err)
	}
	if got := storedName(t, testutil.Id(101)); got != "push Day" {
		t.Errorf("expected the other user's template to keep its name, got %q", got)
	}
}

func TestTemplateRepository_PutTemplate_UserNotFound(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	_, err := repo.PutTemplate(ctx, template.Template{TemplateId: uuid.NewV7(), TemplateName: "Ghost Template", UserId: 999999})
	if err == nil {
		t.Fatal("expected an error for a nonexistent user_id, got nil")
	}
}

func TestTemplateRepository_PutTemplate_DifferentUsersCanShareName(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	// "Custom Test Template" is seeded for user 1; user 2 should be free to use the same name.
	created, err := repo.PutTemplate(ctx, template.Template{TemplateId: uuid.NewV7(), TemplateName: "Custom Test Template", UserId: 2})
	if err != nil {
		t.Fatalf("PutTemplate returned error: %v", err)
	}
	if !created {
		t.Error("expected PutTemplate to report the template as created")
	}
}

func TestTemplateRepository_GetTemplatesByUserId(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	templates, err := repo.GetTemplatesByUserId(ctx, 3)
	if err != nil {
		t.Fatalf("GetTemplatesByUserId returned error: %v", err)
	}

	// Most recently performed first, then never-used templates by name, ignoring case.
	wantNames := []string{"push Day", "Pull Day", "Arm Day", "Leg Day"}
	if len(templates) != len(wantNames) {
		t.Fatalf("expected %d templates, got %+v", len(wantNames), templates)
	}
	// Checking ids as well as names catches another user's template with a
	// matching name sneaking into the list.
	wantIds := []uuid.UUID{testutil.Id(101), testutil.Id(103), testutil.Id(104), testutil.Id(102)}
	for i, tmpl := range templates {
		if tmpl.TemplateName != wantNames[i] || tmpl.TemplateId != wantIds[i] {
			t.Errorf("templates[%d] = (%v, %q), want (%v, %q)", i, tmpl.TemplateId, tmpl.TemplateName, wantIds[i], wantNames[i])
		}
	}

	pushDay, pullDay, armDay, legDay := templates[0], templates[1], templates[2], templates[3]

	if armDay.LatestWorkout != nil {
		t.Errorf("expected Arm Day without a latest workout, got %+v", armDay.LatestWorkout)
	}
	if legDay.LatestWorkout != nil {
		t.Errorf("expected Leg Day without a latest workout, got %+v", legDay.LatestWorkout)
	}

	if pullDay.LatestWorkout == nil || pullDay.LatestWorkout.WorkoutId != testutil.Id(204) || len(pullDay.LatestWorkout.Sets) != 1 {
		t.Fatalf("expected Pull Day's latest workout to be 204 with 1 set, got %+v", pullDay.LatestWorkout)
	}

	latest := pushDay.LatestWorkout
	if latest == nil {
		t.Fatal("expected Push Day to have a latest workout")
	}
	// 202 and 203 completed at the same time; the higher id wins the tie.
	if latest.WorkoutId != testutil.Id(203) {
		t.Errorf("expected Push Day's latest workout to be 203, got %v", latest.WorkoutId)
	}
	wantStarted := time.Date(2024, 1, 20, 9, 30, 0, 0, time.UTC)
	wantCompleted := time.Date(2024, 1, 20, 10, 0, 0, 0, time.UTC)
	if !latest.StartedAt.Equal(wantStarted) || !latest.CompletedAt.Equal(wantCompleted) {
		t.Errorf("unexpected times: started %v, completed %v", latest.StartedAt, latest.CompletedAt)
	}

	// Sets come back in the order they were logged.
	type setKey struct {
		exerciseId  uuid.UUID
		reps        uint8
		weightGrams uint32
	}
	wantSets := []setKey{{dumbbellBenchPressId, 10, 20000}, {benchPressId, 8, 60000}, {dumbbellBenchPressId, 9, 20000}}
	if len(latest.Sets) != len(wantSets) {
		t.Fatalf("expected %d sets, got %+v", len(wantSets), latest.Sets)
	}
	for i, s := range latest.Sets {
		got := setKey{s.Exercise.ExerciseId, s.Reps, s.WeightGrams}
		if got != wantSets[i] {
			t.Errorf("Sets[%d] = %+v, want %+v", i, got, wantSets[i])
		}
		if s.Exercise.ExerciseName == "" {
			t.Errorf("Sets[%d] has an empty ExerciseName", i)
		}
	}
}

func TestTemplateRepository_GetTemplatesByUserId_NoTemplates(t *testing.T) {
	ctx := t.Context()
	repo := template.NewPostgresTemplateRepository(testPool)

	templates, err := repo.GetTemplatesByUserId(ctx, 999999)
	if err != nil {
		t.Fatalf("GetTemplatesByUserId returned error: %v", err)
	}
	if templates == nil || len(templates) != 0 {
		t.Errorf("expected a non-nil empty slice, got %#v", templates)
	}
}

func TestTemplateRepository_GetTemplatesByUserId_QueryError(t *testing.T) {
	ctx, cancel := context.WithCancel(t.Context())
	cancel()
	repo := template.NewPostgresTemplateRepository(testPool)

	templates, err := repo.GetTemplatesByUserId(ctx, 3)
	if !errors.Is(err, context.Canceled) {
		t.Fatalf("expected an error wrapping context.Canceled, got %v", err)
	}
	if templates != nil {
		t.Errorf("expected nil templates on error, got %+v", templates)
	}
}
