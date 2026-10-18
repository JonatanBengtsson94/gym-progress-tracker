package template

import (
	"errors"
	"time"
	"unicode/utf8"
	"uuid"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/set"
)

var ErrTemplateAlreadyExists = errors.New("template already exists")
var ErrTemplateNameRequired = errors.New("template name is required")
var ErrTemplateIdTaken = errors.New("template id belongs to another user's template")
var ErrTemplateNameTaken = errors.New("template name is already in use")
var ErrTemplateNameTooLong = errors.New("template name is too long")

// MaxTemplateNameLength is the most characters a template name can have, as the templates table
// stores it in a VARCHAR(100).
const MaxTemplateNameLength = 100

// ValidateTemplateNameLength is ErrTemplateNameTooLong when name has more than MaxTemplateNameLength
// characters.
func ValidateTemplateNameLength(name string) error {
	if utf8.RuneCountInString(name) > MaxTemplateNameLength {
		return ErrTemplateNameTooLong
	}
	return nil
}

type Template struct {
	UserId       uint32
	TemplateId   uuid.UUID
	TemplateName string
}

// LatestWorkout is the most recently completed workout logged under a template.
type LatestWorkout struct {
	WorkoutId   uuid.UUID
	StartedAt   time.Time
	CompletedAt time.Time
	Sets        []set.Set
}

// TemplateWithLatestWorkout has a nil LatestWorkout when no workout has been
// logged under the template yet.
type TemplateWithLatestWorkout struct {
	Template
	LatestWorkout *LatestWorkout
}
