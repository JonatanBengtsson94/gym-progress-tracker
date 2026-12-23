-- MEASUREMENTS

-- What a user measured at one time. A column that is null wasn't measured then.
CREATE TABLE measurements (
  measurement_id UUID PRIMARY KEY DEFAULT uuidv7(),
  user_id INTEGER NOT NULL REFERENCES users(user_id),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  measured_at TIMESTAMP NOT NULL,
  weight_grams INTEGER CHECK (weight_grams > 0),
  shoulders_millimeters INTEGER CHECK (shoulders_millimeters > 0),
  chest_millimeters INTEGER CHECK (chest_millimeters > 0),
  waist_millimeters INTEGER CHECK (waist_millimeters > 0),
  hips_millimeters INTEGER CHECK (hips_millimeters > 0),
  left_arm_millimeters INTEGER CHECK (left_arm_millimeters > 0),
  right_arm_millimeters INTEGER CHECK (right_arm_millimeters > 0),
  left_forearm_millimeters INTEGER CHECK (left_forearm_millimeters > 0),
  right_forearm_millimeters INTEGER CHECK (right_forearm_millimeters > 0),
  left_thigh_millimeters INTEGER CHECK (left_thigh_millimeters > 0),
  right_thigh_millimeters INTEGER CHECK (right_thigh_millimeters > 0),
  left_calf_millimeters INTEGER CHECK (left_calf_millimeters > 0),
  right_calf_millimeters INTEGER CHECK (right_calf_millimeters > 0)
);

CREATE INDEX idx_measurements_user_id
  ON measurements(user_id);
