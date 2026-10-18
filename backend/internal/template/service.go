package template

import (
	"context"
	"strings"
)

type TemplateRepository interface {
	GetTemplatesByUserId(ctx context.Context, userId uint32) ([]TemplateWithLatestWorkout, error)
	PutTemplate(ctx context.Context, template Template) (created bool, err error)
}

type TemplateServiceImpl struct {
	repo TemplateRepository
}

func NewTemplateService(repo TemplateRepository) *TemplateServiceImpl {
	return &TemplateServiceImpl{repo: repo}
}

func (s *TemplateServiceImpl) GetTemplates(ctx context.Context, userId uint32) ([]TemplateWithLatestWorkout, error) {
	return s.repo.GetTemplatesByUserId(ctx, userId)
}

// PutTemplate gives the user's template template.TemplateId the name template.TemplateName, creating
// the template if there is none with that id. created reports which happened.
func (s *TemplateServiceImpl) PutTemplate(ctx context.Context, template Template) (bool, error) {
	if strings.TrimSpace(template.TemplateName) == "" {
		return false, ErrTemplateNameRequired
	}
	if err := ValidateTemplateNameLength(template.TemplateName); err != nil {
		return false, err
	}
	return s.repo.PutTemplate(ctx, template)
}
