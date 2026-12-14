-- Simulated receipt: breakdown of the charge for a stay.
CREATE TABLE charge (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    receipt_number VARCHAR(20) NOT NULL UNIQUE,
    stay_id INT NOT NULL REFERENCES stay (id),
    cash_register_shift_id INT NOT NULL REFERENCES cash_register_shift (id),
    user_id INT NOT NULL REFERENCES user_account (id),
    charged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    shift_price NUMERIC(10, 2) NOT NULL CHECK (shift_price >= 0), -- rate + surcharge
    overtime_minutes INT NOT NULL DEFAULT 0 CHECK (overtime_minutes >= 0),
    overtime_intervals INT NOT NULL DEFAULT 0 CHECK (overtime_intervals >= 0),
    overtime_charge NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (overtime_charge >= 0),
    consumption_amount NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (consumption_amount >= 0),
    discount_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0 CHECK (discount_percentage BETWEEN 0 AND 100),
    discount_amount NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    applied_deposit NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (applied_deposit >= 0),
    total NUMERIC(10, 2) NOT NULL CHECK (total >= 0),
    status VARCHAR(10) NOT NULL DEFAULT 'ISSUED' CHECK (status IN ('ISSUED', 'VOIDED')),
    void_reason VARCHAR(300),
    CHECK (total = shift_price + overtime_charge + consumption_amount - discount_amount - applied_deposit),
    CHECK (status = 'ISSUED' OR void_reason IS NOT NULL)
);

-- A stay can have only one issued charge; voided charges are kept as history
CREATE UNIQUE INDEX uq_charge_issued_stay ON charge (stay_id) WHERE status = 'ISSUED';

CREATE INDEX idx_charge_stay ON charge (stay_id);
CREATE INDEX idx_charge_cash_register_shift ON charge (cash_register_shift_id);
CREATE INDEX idx_charge_user ON charge (user_id);

-- A charge can be paid with several methods. A reservation deposit is also a payment.
CREATE TABLE payment (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cash_register_shift_id INT NOT NULL REFERENCES cash_register_shift (id),
    payment_method_id SMALLINT NOT NULL REFERENCES payment_method (id),
    charge_id INT REFERENCES charge (id),
    reservation_id INT REFERENCES reservation (id),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    reference VARCHAR(40), -- simulated authorization number
    user_id INT NOT NULL REFERENCES user_account (id),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    voided BOOLEAN NOT NULL DEFAULT FALSE,
    -- A payment belongs to exactly one charge or one reservation
    CHECK ((charge_id IS NOT NULL)::int + (reservation_id IS NOT NULL)::int = 1)
);

CREATE INDEX idx_payment_cash_register_shift ON payment (cash_register_shift_id);
CREATE INDEX idx_payment_payment_method ON payment (payment_method_id);
CREATE INDEX idx_payment_charge ON payment (charge_id);
CREATE INDEX idx_payment_reservation ON payment (reservation_id);
CREATE INDEX idx_payment_user ON payment (user_id);
