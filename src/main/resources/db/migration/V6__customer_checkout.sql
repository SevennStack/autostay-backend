-- Customers (RN-07: identified only by license plate or anonymous code).
CREATE TABLE customer (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    license_plate VARCHAR(10) UNIQUE CHECK (license_plate ~ '^[A-Z0-9-]{5,10}$'),
    anonymous_code VARCHAR(12) UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (license_plate IS NOT NULL OR anonymous_code IS NOT NULL)
);

-- Staff work shifts. Not to be confused with stay_shift.
CREATE TABLE staff_shift (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(10) NOT NULL UNIQUE, -- MORNING, AFTERNOON, NIGHT
    start_time TIME NOT NULL,
    end_time TIME NOT NULL
);

CREATE TABLE payment_method (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code VARCHAR(15) NOT NULL UNIQUE, -- CASH, CARD, TRANSFER
    name VARCHAR(30) NOT NULL,
    is_cash BOOLEAN NOT NULL DEFAULT FALSE
);

-- One cash register opening = one receptionist during one staff shift (RN-06).
CREATE TABLE cash_register_shift (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL REFERENCES branch (id),
    user_id INT NOT NULL REFERENCES user_account (id), -- receptionist
    staff_shift_id SMALLINT NOT NULL REFERENCES staff_shift (id),
    opened_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    opening_amount NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (opening_amount >= 0),
    status VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    closed_at TIMESTAMPTZ,
    closed_by INT REFERENCES user_account (id),
    -- opening_amount + cash payments, calculated by the backend in the closing transaction
    expected_cash NUMERIC(10, 2),
    declared_cash NUMERIC(10, 2) CHECK (declared_cash >= 0),
    difference NUMERIC(10, 2) GENERATED ALWAYS AS (declared_cash - expected_cash) STORED,
    closing_comment VARCHAR(500),
    -- A closed register has all of its closing data
    CHECK (status = 'OPEN' OR (closed_at IS NOT NULL AND closed_by IS NOT NULL
                               AND expected_cash IS NOT NULL AND declared_cash IS NOT NULL)),
    -- RN-06: a shortage or surplus requires a comment
    CHECK (status = 'OPEN' OR declared_cash = expected_cash
           OR length(trim(coalesce(closing_comment, ''))) > 0)
);

CREATE INDEX idx_cash_register_shift_branch ON cash_register_shift (branch_id);
CREATE INDEX idx_cash_register_shift_user ON cash_register_shift (user_id);
CREATE INDEX idx_cash_register_shift_staff_shift ON cash_register_shift (staff_shift_id);
CREATE INDEX idx_cash_register_shift_closed_by ON cash_register_shift (closed_by);

-- RN-06: only the manager reopens a register; every reopening is recorded.
CREATE TABLE cash_register_reopening (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cash_register_shift_id INT NOT NULL REFERENCES cash_register_shift (id),
    manager_id INT NOT NULL REFERENCES user_account (id),
    reopened_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    reason VARCHAR(500) NOT NULL,
    previous_difference NUMERIC(10, 2)
);

CREATE INDEX idx_cash_register_reopening_shift ON cash_register_reopening (cash_register_shift_id);
CREATE INDEX idx_cash_register_reopening_manager ON cash_register_reopening (manager_id);
