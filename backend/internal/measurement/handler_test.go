package measurement_test

import (
	"bytes"
	"context"
	"math"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strconv"
	"strings"
	"testing"
	"time"
	"uuid"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/identity"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/measurement"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
)

// contractMeasurements are the measurements the contract files describe, of which the first is the one put.
var contractMeasurements = []measurement.Measurement{
	{
		MeasurementId: uuid.MustParse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d31"),
		MeasuredAt:    time.Date(2026, 9, 30, 6, 30, 0, 0, time.UTC),
		Values:        measurement.Values{WeightGrams: new(uint32(82500)), LeftArmMillimeters: new(uint32(385))},
	},
	{
		MeasurementId: uuid.MustParse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d30"),
		MeasuredAt:    time.Date(2026, 9, 23, 6, 30, 0, 0, time.UTC),
		Values:        measurement.Values{WeightGrams: new(uint32(83100))},
	},
}

// fakeRepository hands out measurements, answers puts with exists and putErr, and records what it's sent.
type fakeRepository struct {
	measurements []measurement.Measurement
	exists       bool
	putErr       error
	put          []measurement.Measurement
	deleted      []uuid.UUID
}

func (r *fakeRepository) GetMeasurementsByUserId(ctx context.Context, userId uint32) ([]measurement.Measurement, error) {
	return r.measurements, nil
}

func (r *fakeRepository) PutMeasurement(ctx context.Context, userId uint32, m measurement.Measurement) (bool, error) {
	r.put = append(r.put, m)
	return !r.exists, r.putErr
}

func (r *fakeRepository) DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error {
	r.deleted = append(r.deleted, measurementId)
	return nil
}

func newHandler(repo *fakeRepository) *measurement.MeasurementHandler {
	return measurement.NewMeasurementHandler(measurement.NewMeasurementService(repo))
}

func newRequest(method, measurementId string, body []byte) *http.Request {
	req := httptest.NewRequest(method, "/measurements", bytes.NewReader(body))
	req.SetPathValue("measurementId", measurementId)
	return req.WithContext(identity.ContextWithUserId(req.Context(), 1))
}

func TestMeasurementContract_GetMeasurements(t *testing.T) {
	rec := httptest.NewRecorder()

	newHandler(&fakeRepository{measurements: contractMeasurements}).GetMeasurements(rec, newRequest(http.MethodGet, "", nil))

	testutil.AssertJSONEqual(t, rec.Body.Bytes(), testutil.ContractFile(t, "get_measurements.response.json"))
}

func TestMeasurementContract_PutMeasurement(t *testing.T) {
	want := contractMeasurements[0]
	for _, tt := range []struct {
		exists     bool
		wantStatus int
	}{
		{exists: false, wantStatus: http.StatusCreated},
		{exists: true, wantStatus: http.StatusOK},
	} {
		repo := &fakeRepository{exists: tt.exists}
		rec := httptest.NewRecorder()

		newHandler(repo).PutMeasurement(rec, newRequest(http.MethodPut, want.MeasurementId.String(), testutil.ContractFile(t, "put_measurement.request.json")))

		if rec.Code != tt.wantStatus {
			t.Errorf("exists %t: expected status %d, got %d", tt.exists, tt.wantStatus, rec.Code)
		}
		if !reflect.DeepEqual(repo.put, []measurement.Measurement{want}) {
			t.Errorf("expected %+v to be put, got %+v", want, repo.put)
		}
		testutil.AssertJSONEqual(t, rec.Body.Bytes(), testutil.ContractFile(t, "measurement.response.json"))
	}
}

func TestMeasurementHandler_PutMeasurement_BadRequest(t *testing.T) {
	id := contractMeasurements[0].MeasurementId.String()
	for name, tt := range map[string]struct{ measurementId, body string }{
		"invalid id":      {"1", `{"measured_at": "2026-09-30T06:30:00Z", "weight_grams": 82500}`},
		"no time":         {id, `{"weight_grams": 82500}`},
		"no values":       {id, `{"measured_at": "2026-09-30T06:30:00Z"}`},
		"zero":            {id, `{"measured_at": "2026-09-30T06:30:00Z", "weight_grams": 82500, "right_calf_millimeters": 0}`},
		"negative value":  {id, `{"measured_at": "2026-09-30T06:30:00Z", "weight_grams": -1}`},
		"value too large": {id, `{"measured_at": "2026-09-30T06:30:00Z", "weight_grams": ` + strconv.Itoa(math.MaxInt32+1) + `}`},
	} {
		t.Run(name, func(t *testing.T) {
			repo := &fakeRepository{}
			rec := httptest.NewRecorder()

			newHandler(repo).PutMeasurement(rec, newRequest(http.MethodPut, tt.measurementId, []byte(tt.body)))

			if rec.Code != http.StatusBadRequest {
				t.Errorf("expected status 400, got %d", rec.Code)
			}
			if len(repo.put) != 0 {
				t.Errorf("expected nothing to be stored, got %+v", repo.put)
			}
		})
	}
}

func TestMeasurementHandler_PutMeasurement_IdTaken(t *testing.T) {
	repo := &fakeRepository{putErr: measurement.ErrMeasurementIdTaken}
	rec := httptest.NewRecorder()

	newHandler(repo).PutMeasurement(rec, newRequest(http.MethodPut, contractMeasurements[0].MeasurementId.String(), testutil.ContractFile(t, "put_measurement.request.json")))

	if rec.Code != http.StatusConflict {
		t.Errorf("expected status 409, got %d", rec.Code)
	}
}

func TestMeasurementHandler_DeleteMeasurement(t *testing.T) {
	repo := &fakeRepository{}
	id := contractMeasurements[0].MeasurementId
	rec := httptest.NewRecorder()

	newHandler(repo).DeleteMeasurement(rec, newRequest(http.MethodDelete, id.String(), nil))

	if rec.Code != http.StatusNoContent {
		t.Errorf("expected status 204, got %d", rec.Code)
	}
	if !reflect.DeepEqual(repo.deleted, []uuid.UUID{id}) {
		t.Errorf("expected %v to be deleted, got %v", id, repo.deleted)
	}
}

func TestMeasurementHandler_NeedsAUser(t *testing.T) {
	handler := newHandler(&fakeRepository{})
	for name, handle := range map[string]http.HandlerFunc{
		"get":    handler.GetMeasurements,
		"put":    handler.PutMeasurement,
		"delete": handler.DeleteMeasurement,
	} {
		rec := httptest.NewRecorder()

		handle(rec, httptest.NewRequest(http.MethodGet, "/measurements", strings.NewReader("{}")))

		if rec.Code != http.StatusUnauthorized {
			t.Errorf("%s: expected status 401, got %d", name, rec.Code)
		}
	}
}
