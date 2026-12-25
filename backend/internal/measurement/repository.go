package measurement

import (
	"context"
	"errors"
	"fmt"
	"uuid"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type PostgresMeasurementRepository struct {
	db *pgxpool.Pool
}

func NewPostgresMeasurementRepository(db *pgxpool.Pool) *PostgresMeasurementRepository {
	return &PostgresMeasurementRepository{db: db}
}

// GetMeasurements lists the measurements that match filter by when they were measured, newest first.
// The result is never nil, so an empty list serializes as an empty array.
func (r *PostgresMeasurementRepository) GetMeasurements(ctx context.Context, filter listing.Filter) ([]Measurement, error) {
	// A LIMIT of NULL is none.
	query := `
		SELECT measurement_id, user_id, measured_at,
			weight_grams, shoulders_millimeters, chest_millimeters, waist_millimeters,
			hips_millimeters, left_arm_millimeters, right_arm_millimeters, left_forearm_millimeters,
			right_forearm_millimeters, left_thigh_millimeters, right_thigh_millimeters,
			left_calf_millimeters, right_calf_millimeters
		FROM measurements
		WHERE user_id = ANY($1) AND ($2::timestamp IS NULL OR measured_at <= $2)
		ORDER BY measured_at DESC, measurement_id DESC
		LIMIT $3
	`
	rows, err := r.db.Query(ctx, query, filter.UserIds, filter.Until, filter.Limit)
	if err != nil {
		return nil, fmt.Errorf("Get measurements failed: %w", err)
	}
	defer rows.Close()

	measurements := make([]Measurement, 0)
	for rows.Next() {
		var m Measurement
		if err := rows.Scan(
			&m.MeasurementId,
			&m.UserId,
			&m.MeasuredAt,
			&m.Values.WeightGrams,
			&m.Values.ShouldersMillimeters,
			&m.Values.ChestMillimeters,
			&m.Values.WaistMillimeters,
			&m.Values.HipsMillimeters,
			&m.Values.LeftArmMillimeters,
			&m.Values.RightArmMillimeters,
			&m.Values.LeftForearmMillimeters,
			&m.Values.RightForearmMillimeters,
			&m.Values.LeftThighMillimeters,
			&m.Values.RightThighMillimeters,
			&m.Values.LeftCalfMillimeters,
			&m.Values.RightCalfMillimeters,
		); err != nil {
			return nil, fmt.Errorf("Scan measurement failed: %w", err)
		}
		measurements = append(measurements, m)
	}
	if err := rows.Err(); err != nil {
		return nil, fmt.Errorf("Row iteration failed: %w", err)
	}

	return measurements, nil
}

// PutMeasurement replaces the user's measurement with measurement.MeasurementId, or creates it if there is
// none. created reports which happened. An id taken by another user's measurement is ErrMeasurementIdTaken.
func (r *PostgresMeasurementRepository) PutMeasurement(ctx context.Context, userId uint32, measurement Measurement) (created bool, err error) {
	// Returns no row when the measurement belongs to another user.
	query := `
		INSERT INTO measurements (
			measurement_id, user_id, measured_at,
			weight_grams, shoulders_millimeters, chest_millimeters, waist_millimeters,
			hips_millimeters, left_arm_millimeters, right_arm_millimeters, left_forearm_millimeters,
			right_forearm_millimeters, left_thigh_millimeters, right_thigh_millimeters,
			left_calf_millimeters, right_calf_millimeters
		)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16)
		ON CONFLICT (measurement_id) DO UPDATE SET
			measured_at = EXCLUDED.measured_at,
			weight_grams = EXCLUDED.weight_grams,
			shoulders_millimeters = EXCLUDED.shoulders_millimeters,
			chest_millimeters = EXCLUDED.chest_millimeters,
			waist_millimeters = EXCLUDED.waist_millimeters,
			hips_millimeters = EXCLUDED.hips_millimeters,
			left_arm_millimeters = EXCLUDED.left_arm_millimeters,
			right_arm_millimeters = EXCLUDED.right_arm_millimeters,
			left_forearm_millimeters = EXCLUDED.left_forearm_millimeters,
			right_forearm_millimeters = EXCLUDED.right_forearm_millimeters,
			left_thigh_millimeters = EXCLUDED.left_thigh_millimeters,
			right_thigh_millimeters = EXCLUDED.right_thigh_millimeters,
			left_calf_millimeters = EXCLUDED.left_calf_millimeters,
			right_calf_millimeters = EXCLUDED.right_calf_millimeters,
			updated_at = CURRENT_TIMESTAMP
		WHERE measurements.user_id = EXCLUDED.user_id
		RETURNING old.measurement_id IS NULL
	`
	err = r.db.QueryRow(ctx, query,
		measurement.MeasurementId,
		userId,
		// The column has no time zone, and pgx would store the time as it reads in the one it's in.
		measurement.MeasuredAt.UTC(),
		measurement.Values.WeightGrams,
		measurement.Values.ShouldersMillimeters,
		measurement.Values.ChestMillimeters,
		measurement.Values.WaistMillimeters,
		measurement.Values.HipsMillimeters,
		measurement.Values.LeftArmMillimeters,
		measurement.Values.RightArmMillimeters,
		measurement.Values.LeftForearmMillimeters,
		measurement.Values.RightForearmMillimeters,
		measurement.Values.LeftThighMillimeters,
		measurement.Values.RightThighMillimeters,
		measurement.Values.LeftCalfMillimeters,
		measurement.Values.RightCalfMillimeters,
	).Scan(&created)
	if errors.Is(err, pgx.ErrNoRows) {
		return false, ErrMeasurementIdTaken
	}
	if err != nil {
		return false, fmt.Errorf("Put measurement failed: %w", err)
	}
	return created, nil
}

// DeleteMeasurement deletes the user's measurement. It does nothing if the user has no such measurement.
func (r *PostgresMeasurementRepository) DeleteMeasurement(ctx context.Context, userId uint32, measurementId uuid.UUID) error {
	query := `DELETE FROM measurements WHERE measurement_id = $1 AND user_id = $2`
	if _, err := r.db.Exec(ctx, query, measurementId, userId); err != nil {
		return fmt.Errorf("Delete measurement failed: %w", err)
	}
	return nil
}
