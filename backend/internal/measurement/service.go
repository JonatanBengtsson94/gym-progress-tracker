package measurement

import (
	"context"
	"math"
	"uuid"
)

// maxValue is the largest value the int4 columns backing values can hold.
const maxValue = math.MaxInt32

type MeasurementRepository interface {
	GetMeasurementsByUserId(ctx context.Context, userId uint32) ([]Measurement, error)
	PutMeasurement(ctx context.Context, userId uint32, measurement Measurement) (created bool, err error)
	DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error
}

type MeasurementServiceImpl struct {
	repo MeasurementRepository
}

func NewMeasurementService(repo MeasurementRepository) *MeasurementServiceImpl {
	return &MeasurementServiceImpl{repo: repo}
}

func (s *MeasurementServiceImpl) GetMeasurements(ctx context.Context, userId uint32) ([]Measurement, error) {
	return s.repo.GetMeasurementsByUserId(ctx, userId)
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
