package measurement

import (
	"errors"
	"time"
	"uuid"
)

var ErrMeasurementIdTaken = errors.New("measurement id is already in use")
var ErrMeasuredAtRequired = errors.New("measured_at is required")
var ErrValuesRequired = errors.New("measurement must contain at least one value")
var ErrValueOutOfRange = errors.New("value is out of range")

// A Measurement is what a user measured at one time.
type Measurement struct {
	MeasurementId uuid.UUID
	UserId        uint32
	MeasuredAt    time.Time
	Values        Values
}

// Values has nil for what wasn't measured.
type Values struct {
	WeightGrams             *uint32
	ShouldersMillimeters    *uint32
	ChestMillimeters        *uint32
	WaistMillimeters        *uint32
	HipsMillimeters         *uint32
	LeftArmMillimeters      *uint32
	RightArmMillimeters     *uint32
	LeftForearmMillimeters  *uint32
	RightForearmMillimeters *uint32
	LeftThighMillimeters    *uint32
	RightThighMillimeters   *uint32
	LeftCalfMillimeters     *uint32
	RightCalfMillimeters    *uint32
}

// measured returns the values that aren't nil.
func (v Values) measured() []uint32 {
	var measured []uint32
	for _, value := range []*uint32{
		v.WeightGrams,
		v.ShouldersMillimeters,
		v.ChestMillimeters,
		v.WaistMillimeters,
		v.HipsMillimeters,
		v.LeftArmMillimeters,
		v.RightArmMillimeters,
		v.LeftForearmMillimeters,
		v.RightForearmMillimeters,
		v.LeftThighMillimeters,
		v.RightThighMillimeters,
		v.LeftCalfMillimeters,
		v.RightCalfMillimeters,
	} {
		if value != nil {
			measured = append(measured, *value)
		}
	}
	return measured
}
