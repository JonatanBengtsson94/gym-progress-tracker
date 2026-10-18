package template_test

import (
	"context"
	"errors"
	"reflect"
	"strings"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
)

type mockTemplateRepository struct {
	getTemplatesFunc func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error)
	putTemplateFunc  func(ctx context.Context, tmpl template.Template) (bool, error)
}

func (m *mockTemplateRepository) GetTemplatesByUserId(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
	return m.getTemplatesFunc(ctx, userId)
}

func (m *mockTemplateRepository) PutTemplate(ctx context.Context, tmpl template.Template) (bool, error) {
	return m.putTemplateFunc(ctx, tmpl)
}

func TestTemplateService_PutTemplate(t *testing.T) {
	ctx := t.Context()
	input := template.Template{TemplateId: testutil.Id(1), TemplateName: "Pull Day", UserId: 42}

	for _, wantCreated := range []bool{true, false} {
		var got template.Template
		repo := &mockTemplateRepository{
			putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
				got = tmpl
				return wantCreated, nil
			},
		}

		created, err := template.NewTemplateService(repo).PutTemplate(ctx, input)
		if err != nil {
			t.Fatalf("PutTemplate returned error: %v", err)
		}
		if got != input || created != wantCreated {
			t.Errorf("expected repo to receive %+v and report created %v, got %+v and %v", input, wantCreated, got, created)
		}
	}
}

func TestTemplateService_PutTemplate_NameRequired(t *testing.T) {
	ctx := t.Context()

	repo := &mockTemplateRepository{
		putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
			t.Fatal("PutTemplate should not be called for an empty template_name")
			return false, nil
		},
	}

	_, err := template.NewTemplateService(repo).PutTemplate(ctx, template.Template{TemplateId: testutil.Id(1), TemplateName: "   ", UserId: 42})
	if !errors.Is(err, template.ErrTemplateNameRequired) {
		t.Fatalf("Expected ErrTemplateNameRequired, got %v", err)
	}
}

func TestTemplateService_PutTemplate_RepoError(t *testing.T) {
	ctx := t.Context()

	repo := &mockTemplateRepository{
		putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
			return false, template.ErrTemplateNameTaken
		},
	}

	_, err := template.NewTemplateService(repo).PutTemplate(ctx, template.Template{TemplateId: testutil.Id(1), TemplateName: "Pull Day", UserId: 42})
	if !errors.Is(err, template.ErrTemplateNameTaken) {
		t.Fatalf("Expected ErrTemplateNameTaken, got %v", err)
	}
}

func TestTemplateService_GetTemplates(t *testing.T) {
	ctx := t.Context()
	templates := []template.TemplateWithLatestWorkout{
		{Template: template.Template{TemplateId: testutil.Id(1), TemplateName: "Push Day", UserId: 42}, LatestWorkout: &template.LatestWorkout{WorkoutId: testutil.Id(3)}},
	}

	var gotUserId uint32
	repo := &mockTemplateRepository{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			gotUserId = userId
			return templates, nil
		},
	}

	service := template.NewTemplateService(repo)

	result, err := service.GetTemplates(ctx, 42)
	if err != nil {
		t.Fatalf("GetTemplates returned error: %v", err)
	}

	if gotUserId != 42 {
		t.Errorf("expected repo to receive userId 42, got %d", gotUserId)
	}
	if !reflect.DeepEqual(result, templates) {
		t.Errorf("GetTemplates() = %+v, want %+v", result, templates)
	}
}

func TestTemplateService_GetTemplates_RepoError(t *testing.T) {
	ctx := t.Context()
	wantErr := errors.New("db exploded")

	repo := &mockTemplateRepository{
		getTemplatesFunc: func(ctx context.Context, userId uint32) ([]template.TemplateWithLatestWorkout, error) {
			return nil, wantErr
		},
	}

	service := template.NewTemplateService(repo)

	_, err := service.GetTemplates(ctx, 42)
	if !errors.Is(err, wantErr) {
		t.Fatalf("Expected error to wrap %v, got %v", wantErr, err)
	}
}

func TestTemplateService_PutTemplate_NameTooLong(t *testing.T) {
	ctx := t.Context()

	repo := &mockTemplateRepository{
		putTemplateFunc: func(ctx context.Context, tmpl template.Template) (bool, error) {
			t.Fatal("PutTemplate should not be called for a template_name that is too long")
			return false, nil
		},
	}

	name := strings.Repeat("a", template.MaxTemplateNameLength+1)
	_, err := template.NewTemplateService(repo).PutTemplate(ctx, template.Template{TemplateId: testutil.Id(1), TemplateName: name, UserId: 42})
	if !errors.Is(err, template.ErrTemplateNameTooLong) {
		t.Fatalf("Expected ErrTemplateNameTooLong, got %v", err)
	}
}
