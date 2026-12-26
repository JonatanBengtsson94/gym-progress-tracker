package measurement

import (
	"context"
	"errors"
	"net/http"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/httpx"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/identity"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
)

type MeasurementService interface {
	GetMeasurements(ctx context.Context, userId uint32, filter listing.Filter) ([]Measurement, error)
	PutMeasurement(ctx context.Context, userId uint32, measurement Measurement) (created bool, err error)
	DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error
}

type MeasurementHandler struct {
	service MeasurementService
}

func NewMeasurementHandler(service MeasurementService) *MeasurementHandler {
	return &MeasurementHandler{service: service}
}

// measurementValues leaves out what wasn't measured.
type measurementValues struct {
	WeightGrams             *uint32 `json:"weight_grams,omitempty"`
	ShouldersMillimeters    *uint32 `json:"shoulders_millimeters,omitempty"`
	ChestMillimeters        *uint32 `json:"chest_millimeters,omitempty"`
	WaistMillimeters        *uint32 `json:"waist_millimeters,omitempty"`
	HipsMillimeters         *uint32 `json:"hips_millimeters,omitempty"`
	LeftArmMillimeters      *uint32 `json:"left_arm_millimeters,omitempty"`
	RightArmMillimeters     *uint32 `json:"right_arm_millimeters,omitempty"`
	LeftForearmMillimeters  *uint32 `json:"left_forearm_millimeters,omitempty"`
	RightForearmMillimeters *uint32 `json:"right_forearm_millimeters,omitempty"`
	LeftThighMillimeters    *uint32 `json:"left_thigh_millimeters,omitempty"`
	RightThighMillimeters   *uint32 `json:"right_thigh_millimeters,omitempty"`
	LeftCalfMillimeters     *uint32 `json:"left_calf_millimeters,omitempty"`
	RightCalfMillimeters    *uint32 `json:"right_calf_millimeters,omitempty"`
}

type MeasurementResponse struct {
	MeasurementId uuid.UUID `json:"measurement_id"`
	UserId        uint32    `json:"user_id"`
	MeasuredAt    time.Time `json:"measured_at"`
	measurementValues
}

type MeasurementsResponse struct {
	Measurements []MeasurementResponse `json:"measurements"`
}

type putMeasurementRequest struct {
	MeasuredAt time.Time `json:"measured_at"`
	measurementValues
}

func toMeasurementResponse(m Measurement) MeasurementResponse {
	return MeasurementResponse{
		MeasurementId:     m.MeasurementId,
		UserId:            m.UserId,
		MeasuredAt:        m.MeasuredAt,
		measurementValues: measurementValues(m.Values),
	}
}

// GetMeasurements lists measurements, newest first. The query parameters are those of
// listing.ParseFilter: user_id says whose, which can be the user's own and their friends', and until
// compares with measured_at. Asking for the measurements of someone who isn't a friend is 403 Forbidden,
// whether or not they exist.
func (h *MeasurementHandler) GetMeasurements(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	filter, ok := listing.ParseFilter(w, r)
	if !ok {
		return
	}

	measurements, err := h.service.GetMeasurements(r.Context(), userId, filter)
	switch {
	case errors.Is(err, listing.ErrNotFriends):
		http.Error(w, "Not friends with this user", http.StatusForbidden)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	response := make([]MeasurementResponse, len(measurements))
	for i, m := range measurements {
		response[i] = toMeasurementResponse(m)
	}
	httpx.WriteJSON(w, http.StatusOK, MeasurementsResponse{Measurements: response})
}

// writeMeasurementError maps an error from the measurement service to an HTTP
// response, falling back to a logged 500 for anything unexpected.
func writeMeasurementError(w http.ResponseWriter, err error) {
	switch {
	case errors.Is(err, ErrMeasurementIdTaken):
		http.Error(w, "measurement_id is already in use", http.StatusConflict)
	case errors.Is(err, ErrMeasuredAtRequired):
		http.Error(w, "measured_at is required", http.StatusBadRequest)
	case errors.Is(err, ErrValuesRequired):
		http.Error(w, "at least one value is required", http.StatusBadRequest)
	case errors.Is(err, ErrValueOutOfRange):
		http.Error(w, "a value is out of range", http.StatusBadRequest)
	default:
		httpx.InternalError(w, err)
	}
}

// PutMeasurement makes the user's measurement with the measurement_id in the path match the body, so
// sending the same body again changes nothing. A measurement that doesn't exist yet is created and gets
// 201 Created; an existing one has its time and values replaced and gets 200 OK. A value left out of the
// body wasn't measured. A measurement_id belonging to another user's measurement is 409 Conflict.
func (h *MeasurementHandler) PutMeasurement(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	measurementId, err := uuid.Parse(r.PathValue("measurementId"))
	if err != nil {
		http.Error(w, "Invalid measurement_id", http.StatusBadRequest)
		return
	}

	var req putMeasurementRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	measurement := Measurement{
		MeasurementId: measurementId,
		UserId:        userId,
		MeasuredAt:    req.MeasuredAt,
		Values:        Values(req.measurementValues),
	}
	created, err := h.service.PutMeasurement(r.Context(), userId, measurement)
	if err != nil {
		writeMeasurementError(w, err)
		return
	}

	status := http.StatusOK
	if created {
		status = http.StatusCreated
	}
	httpx.WriteJSON(w, status, toMeasurementResponse(measurement))
}

// DeleteMeasurement deletes the user's measurement with the measurement_id in the path and responds
// 204 No Content, also if they have no such measurement.
func (h *MeasurementHandler) DeleteMeasurement(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	measurementId, err := uuid.Parse(r.PathValue("measurementId"))
	if err != nil {
		http.Error(w, "Invalid measurement_id", http.StatusBadRequest)
		return
	}

	if err := h.service.DeleteMeasurement(r.Context(), userId, measurementId); err != nil {
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}
