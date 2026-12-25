package measurement

import (
	"context"
	"math"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
)

// maxValue is the largest value the int4 columns backing values can hold.
const maxValue = math.MaxInt32

type MeasurementRepository interface {
	GetMeasurements(ctx context.Context, filter listing.Filter) ([]Measurement, error)
	PutMeasurement(ctx context.Context, userId uint32, measurement Measurement) (created bool, err error)
	DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error
}

type MeasurementServiceImpl struct {
	repo       MeasurementRepository
	friendRepo listing.FriendRepository
}

func NewMeasurementService(repo MeasurementRepository, friendRepo listing.FriendRepository) *MeasurementServiceImpl {
	return &MeasurementServiceImpl{repo: repo, friendRepo: friendRepo}
}

// GetMeasurements lists measurements for userId, who can see their own and their friends'. Asking for
// anyone else's is listing.ErrNotFriends.
func (s *MeasurementServiceImpl) GetMeasurements(ctx context.Context, userId uint32, filter listing.Filter) ([]Measurement, error) {
	if err := filter.CheckAccess(ctx, s.friendRepo, userId); err != nil {
		return nil, err
	}
	return s.repo.GetMeasurements(ctx, filter)
}

// PutMeasurement makes the user's measurement with measurement.MeasurementId match measurement, creating
// it if there is none. created reports which happened.
func (s *MeasurementServiceImpl) PutMeasurement(ctx context.Context, userId uint32, measurement Measurement) (created bool, err error) {
	if measurement.MeasuredAt.IsZero() {
		return false, ErrMeasuredAtRequired
	}
	measured := measurement.Values.measured()
	if len(measured) == 0 {
		return false, ErrValuesRequired
	}
	for _, value := range measured {
		if value == 0 || value > maxValue {
			return false, ErrValueOutOfRange
		}
	}
	return s.repo.PutMeasurement(ctx, userId, measurement)
}

// DeleteMeasurement deletes the user's measurement. It does nothing if they have no such measurement.
func (s *MeasurementServiceImpl) DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error {
	return s.repo.DeleteMeasurement(ctx, userId, measurementId)
}
