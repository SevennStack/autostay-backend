-- Reservations (RN-04).
CREATE TABLE reservation (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    customer_id INT NOT NULL REFERENCES customer (id),
    stay_shift_id SMALLINT NOT NULL REFERENCES stay_shift (id),
    user_id INT NOT NULL REFERENCES user_account (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expected_arrival_at TIMESTAMPTZ NOT NULL,
    estimated_amount NUMERIC(10, 2) NOT NULL CHECK (estimated_amount > 0),
    deposit_percentage NUMERIC(5, 2) NOT NULL CHECK (deposit_percentage BETWEEN 0 AND 100),
    deposit_amount NUMERIC(10, 2) NOT NULL CHECK (deposit_amount >= 0),
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'FULFILLED', 'NO_SHOW', 'CANCELLED', 'VOIDED')),
    deposit_retained BOOLEAN NOT NULL DEFAULT FALSE, -- TRUE for NO_SHOW
    closed_at TIMESTAMPTZ,
    void_reason VARCHAR(300),
    CHECK (status <> 'NO_SHOW' OR deposit_retained)
);

CREATE INDEX idx_reservation_room ON reservation (room_id);
CREATE INDEX idx_reservation_customer ON reservation (customer_id);
CREATE INDEX idx_reservation_stay_shift ON reservation (stay_shift_id);
CREATE INDEX idx_reservation_user ON reservation (user_id);

-- Stays: check-in and check-out.
CREATE TABLE stay (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    customer_id INT NOT NULL REFERENCES customer (id),
    stay_shift_id SMALLINT NOT NULL REFERENCES stay_shift (id),
    reservation_id INT UNIQUE REFERENCES reservation (id),
    check_in_user_id INT NOT NULL REFERENCES user_account (id),
    check_in_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    scheduled_end_at TIMESTAMPTZ NOT NULL,
    -- Rates in force at check-in (historical value, not redundancy)
    rate_id INT NOT NULL REFERENCES rate (id),
    overtime_rate_id INT NOT NULL REFERENCES overtime_rate (id),
    surcharge_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0,
    -- Check-out
    check_out_user_id INT REFERENCES user_account (id),
    check_out_at TIMESTAMPTZ,
    status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'COMPLETED', 'VOIDED')),
    void_reason VARCHAR(300),
    CHECK (scheduled_end_at > check_in_at),
    CHECK (check_out_at IS NULL OR check_out_at >= check_in_at),
    CHECK (status <> 'COMPLETED' OR (check_out_at IS NOT NULL AND check_out_user_id IS NOT NULL))
);

-- A room can have only one active stay at a time
CREATE UNIQUE INDEX uq_stay_active_room ON stay (room_id) WHERE status = 'ACTIVE';

CREATE INDEX idx_stay_room ON stay (room_id);
CREATE INDEX idx_stay_customer ON stay (customer_id);
CREATE INDEX idx_stay_stay_shift ON stay (stay_shift_id);
CREATE INDEX idx_stay_check_in_user ON stay (check_in_user_id);
CREATE INDEX idx_stay_rate ON stay (rate_id);
CREATE INDEX idx_stay_overtime_rate ON stay (overtime_rate_id);
CREATE INDEX idx_stay_check_out_user ON stay (check_out_user_id);
