CREATE TABLE room_type (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE, -- Standard, Jacuzzi, Suite
    description VARCHAR(200) NOT NULL
);

-- Stay shifts purchased by the customer. Not to be confused with staff shifts.
CREATE TABLE stay_shift (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE, -- 3H, 6H, 12H, NIGHT
    name VARCHAR(30) NOT NULL,
    duration_minutes INT CHECK (duration_minutes > 0), -- NULL for NIGHT
    start_time TIME, -- NIGHT only: 22:00
    end_time TIME, -- NIGHT only: 06:00
    CHECK (
        (duration_minutes IS NOT NULL AND start_time IS NULL AND end_time IS NULL)
        OR (duration_minutes IS NULL AND start_time IS NOT NULL AND end_time IS NOT NULL)
    )
);

-- Base rate by room type and stay shift (RN-01). Versioned by validity period
-- so that price changes do not alter historical charges.
CREATE TABLE rate (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_type_id SMALLINT NOT NULL REFERENCES room_type (id),
    stay_shift_id SMALLINT NOT NULL REFERENCES stay_shift (id),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    valid_from DATE NOT NULL DEFAULT CURRENT_DATE,
    valid_until DATE,
    CHECK (valid_until IS NULL OR valid_until >= valid_from),
    UNIQUE (room_type_id, stay_shift_id, valid_from)
);

CREATE INDEX idx_rate_stay_shift ON rate (stay_shift_id);

-- Overtime hourly rate by room type (RN-02), also versioned.
CREATE TABLE overtime_rate (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_type_id SMALLINT NOT NULL REFERENCES room_type (id),
    hourly_amount NUMERIC(10, 2) NOT NULL CHECK (hourly_amount > 0),
    valid_from DATE NOT NULL DEFAULT CURRENT_DATE,
    valid_until DATE,
    CHECK (valid_until IS NULL OR valid_until >= valid_from),
    UNIQUE (room_type_id, valid_from)
);

-- Days with a surcharge (Friday, Saturday, Sunday). ISO: 1=Monday ... 7=Sunday.
CREATE TABLE surcharge_day (
    iso_day SMALLINT PRIMARY KEY CHECK (iso_day BETWEEN 1 AND 7),
    name VARCHAR(10) NOT NULL,
    percentage NUMERIC(5, 2) NOT NULL CHECK (percentage >= 0)
);

CREATE TABLE room (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL REFERENCES branch (id),
    room_type_id SMALLINT NOT NULL REFERENCES room_type (id),
    number VARCHAR(10) NOT NULL,
    garage_number VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'RESERVED', 'OCCUPIED', 'CLEANING', 'MAINTENANCE')),
    status_since TIMESTAMPTZ NOT NULL DEFAULT now(),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (branch_id, number),
    UNIQUE (branch_id, garage_number)
);

CREATE INDEX idx_room_room_type ON room (room_type_id);

-- Room lifecycle history (feeds the dashboard and time reports).
CREATE TABLE room_status_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    previous_status VARCHAR(20) NOT NULL,
    new_status VARCHAR(20) NOT NULL,
    user_id INT REFERENCES user_account (id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_room_status_history_room ON room_status_history (room_id);
CREATE INDEX idx_room_status_history_user ON room_status_history (user_id);
