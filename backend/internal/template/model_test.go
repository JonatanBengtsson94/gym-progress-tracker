package template_test

import (
	"errors"
	"strings"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
)

func TestValidateTemplateNameLength(t *testing.T) {
	tests := []struct {
		name    string
		input   string
		wantErr error
	}{
		{"at the limit", strings.Repeat("a", template.MaxTemplateNameLength), nil},
		{"over the limit", strings.Repeat("a", template.MaxTemplateNameLength+1), template.ErrTemplateNameTooLong},
		// Each "ö" is two bytes but one character.
		{"multi-byte characters at the limit", strings.Repeat("ö", template.MaxTemplateNameLength), nil},
		{"multi-byte characters over the limit", strings.Repeat("ö", template.MaxTemplateNameLength+1), template.ErrTemplateNameTooLong},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := template.ValidateTemplateNameLength(tt.input); !errors.Is(err, tt.wantErr) {
				t.Errorf("ValidateTemplateNameLength() = %v, want %v", err, tt.wantErr)
			}
		})
	}
}
