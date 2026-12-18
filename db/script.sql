-- =====================================================================
-- AutoStay - full database creation script (PostgreSQL 18)
--
-- Builds the same final database as the Flyway migrations V1 to V22
-- in src/main/resources/db/migration, including the initial data.
-- Run it on an EMPTY database:
--   psql -d autostay -v ON_ERROR_STOP=1 -f db/script.sql
--
-- The application does not use this file: when the backend starts, Flyway
-- applies the migrations. Do not run this script on a database that the
-- backend will use, or Flyway will fail because the tables already exist.
-- When a new migration is added, add it at the end of this script too.
-- =====================================================================

BEGIN;

-- Required by crypt() and gen_salt() for the demo administrator password.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =====================================================================
-- IDENTITY: branches, roles, users and sessions (V1 to V4)
-- =====================================================================

CREATE TABLE branch (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    address VARCHAR(200) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    CONSTRAINT branch_name_key UNIQUE (name)
);

CREATE TABLE role (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    CONSTRAINT role_name_key UNIQUE (name)
);

CREATE TABLE user_account (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    -- Case-sensitive, letters and digits only, 4 to 20 characters
    username VARCHAR(20) COLLATE "C" NOT NULL,
    -- Only a BCrypt hash is accepted, never a plain-text password
    password_hash VARCHAR(100) NOT NULL,
    role_id SMALLINT NOT NULL,
    branch_id INT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    failed_attempts SMALLINT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT user_account_username_key UNIQUE (username),
    CONSTRAINT user_account_username_check CHECK (username ~ '^[A-Za-z0-9]{4,20}$'),
    CONSTRAINT user_account_password_hash_check
        CHECK (password_hash ~ '^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$'),
    CONSTRAINT user_account_role_id_fkey FOREIGN KEY (role_id) REFERENCES role (id),
    CONSTRAINT user_account_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES branch (id),
    CONSTRAINT user_account_failed_attempts_check CHECK (failed_attempts >= 0)
);

CREATE INDEX idx_user_account_role ON user_account (role_id);
CREATE INDEX idx_user_account_branch ON user_account (branch_id);

-- Login sessions: only a hash of each token is stored.
CREATE TABLE token_credential (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id INT NOT NULL REFERENCES user_account (id),
    token_hash VARCHAR(64) COLLATE "C" NOT NULL UNIQUE
        CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    issued_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CHECK (last_activity_at >= issued_at),
    CHECK (expires_at > last_activity_at),
    CHECK (revoked_at IS NULL OR revoked_at >= issued_at)
);

CREATE INDEX idx_token_credential_user ON token_credential (user_id);

-- The order matters: the application expects these role IDs (1 to 5).
INSERT INTO role (name) VALUES ('Administrador'), ('Gerente'), ('Recepcionista'), ('Camarera'), ('Cocina');

INSERT INTO branch (name, address, phone)
VALUES ('Sucursal Central', 'Zona 1, Quetzaltenango', '77000000');

-- Demo administrator: username admin, password admin1234.
INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
VALUES ('Administrador', 'admin', crypt('admin1234', gen_salt('bf', 12)), 1, 1);

-- =====================================================================
-- V5: rooms and rates
-- =====================================================================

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


-- =====================================================================
-- V6: customer checkout
-- =====================================================================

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


-- =====================================================================
-- V7: reservation stay
-- =====================================================================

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


-- =====================================================================
-- V8: collection payment
-- =====================================================================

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


-- =====================================================================
-- V9: complete room catalog
-- =====================================================================

-- Complete the catalog required by HU-01-02 without rewriting the DBA migrations.
INSERT INTO room_type (name, description) VALUES
    ('Estándar', 'Cama matrimonial y garaje privado'),
    ('Jacuzzi', 'Estándar más jacuzzi'),
    ('Suite', 'Jacuzzi más sala y pasaplatos ampliado')
ON CONFLICT (name) DO NOTHING;

ALTER TABLE room ADD COLUMN maintenance_note VARCHAR(200);

-- Support branch-scoped board filters and room-type searches for this feature.
CREATE INDEX idx_room_branch_active_status_number ON room (branch_id, active, status, number, id);
CREATE INDEX idx_room_branch_type_number ON room (branch_id, room_type_id, number, id);


-- =====================================================================
-- V10: seed pricing reference data
-- =====================================================================

-- Seed the fixed-duration and overnight stay shifts used by pricing.
INSERT INTO stay_shift (code, name, duration_minutes, start_time, end_time) VALUES
    ('3H', '3 horas', 180, NULL, NULL),
    ('6H', '6 horas', 360, NULL, NULL),
    ('12H', '12 horas', 720, NULL, NULL),
    ('NIGHT', 'Noche', NULL, '22:00', '06:00')
ON CONFLICT (code) DO NOTHING;

-- Configure the initial weekday surcharge percentages.
INSERT INTO surcharge_day (iso_day, name, percentage) VALUES
    (1, 'Lunes', 0),
    (2, 'Martes', 0),
    (3, 'Miércoles', 0),
    (4, 'Jueves', 0),
    (5, 'Viernes', 20),
    (6, 'Sábado', 20),
    (7, 'Domingo', 20)
ON CONFLICT (iso_day) DO NOTHING;

-- Seed example base rates only where no rate exists for the room type and shift.
INSERT INTO rate (room_type_id, stay_shift_id, amount)
SELECT room_type.id, stay_shift.id, seed.amount
FROM (VALUES
    ('Estándar', '3H', 120.00),
    ('Estándar', '6H', 200.00),
    ('Estándar', '12H', 300.00),
    ('Estándar', 'NIGHT', 350.00),
    ('Jacuzzi', '3H', 180.00),
    ('Jacuzzi', '6H', 300.00),
    ('Jacuzzi', '12H', 450.00),
    ('Jacuzzi', 'NIGHT', 500.00),
    ('Suite', '3H', 250.00),
    ('Suite', '6H', 400.00),
    ('Suite', '12H', 600.00),
    ('Suite', 'NIGHT', 700.00)
) AS seed(room_type_name, shift_code, amount)
JOIN room_type ON room_type.name = seed.room_type_name
JOIN stay_shift ON stay_shift.code = seed.shift_code
WHERE NOT EXISTS (
    SELECT 1 FROM rate existing
    WHERE existing.room_type_id = room_type.id AND existing.stay_shift_id = stay_shift.id
)
ON CONFLICT (room_type_id, stay_shift_id, valid_from) DO NOTHING;

-- Seed example overtime rates only for room types without an existing rate.
INSERT INTO overtime_rate (room_type_id, hourly_amount)
SELECT room_type.id, seed.hourly_amount
FROM (VALUES
    ('Estándar', 40.00),
    ('Jacuzzi', 60.00),
    ('Suite', 80.00)
) AS seed(room_type_name, hourly_amount)
JOIN room_type ON room_type.name = seed.room_type_name
WHERE NOT EXISTS (
    SELECT 1 FROM overtime_rate existing
    WHERE existing.room_type_id = room_type.id
)
ON CONFLICT (room_type_id, valid_from) DO NOTHING;

-- =====================================================================
-- V11: products and orders
-- =====================================================================

-- Product catalog and room orders.
CREATE TABLE product_category (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE product (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category_id SMALLINT NOT NULL REFERENCES product_category (id),
    name VARCHAR(80) NOT NULL UNIQUE,
    price NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    requires_kitchen BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_product_category ON product (category_id);

-- Named customer_order because ORDER is a reserved SQL word.
CREATE TABLE customer_order (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stay_id INT NOT NULL REFERENCES stay (id),
    registered_by INT NOT NULL REFERENCES user_account (id),
    origin VARCHAR(12) NOT NULL CHECK (origin IN ('RECEPTION', 'ROOM')),
    status VARCHAR(15) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PREPARING', 'DELIVERED', 'CANCELLED')),
    ordered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_by INT REFERENCES user_account (id), -- kitchen user
    delivered_at TIMESTAMPTZ,
    charge_id INT REFERENCES charge (id), -- NULL = not charged yet (RN-05)
    CHECK (status <> 'DELIVERED' OR delivered_at IS NOT NULL)
);

CREATE INDEX idx_customer_order_stay ON customer_order (stay_id);
CREATE INDEX idx_customer_order_registered_by ON customer_order (registered_by);
CREATE INDEX idx_customer_order_delivered_by ON customer_order (delivered_by);
CREATE INDEX idx_customer_order_charge ON customer_order (charge_id);
-- Kitchen screen: orders still waiting, oldest first.
CREATE INDEX idx_customer_order_open ON customer_order (ordered_at) WHERE status IN ('PENDING', 'PREPARING');

CREATE TABLE customer_order_item (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id INT NOT NULL REFERENCES customer_order (id),
    product_id INT NOT NULL REFERENCES product (id),
    quantity INT NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0), -- price when the order was placed
    subtotal NUMERIC(10, 2) GENERATED ALWAYS AS (quantity * unit_price) STORED,
    UNIQUE (order_id, product_id) -- also serves searches by order
);

-- Best-selling products report.
CREATE INDEX idx_customer_order_item_product ON customer_order_item (product_id);

-- RN-05: orders can only be added to an active stay.
CREATE FUNCTION fn_require_active_stay_for_order() RETURNS trigger AS $$
BEGIN
    -- Lock the stay so it cannot be checked out while the order is being saved.
    PERFORM 1 FROM stay WHERE id = NEW.stay_id AND status = 'ACTIVE' FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Solo se pueden cargar pedidos a una estancia activa' USING ERRCODE = 'RN051';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_customer_order_active_stay BEFORE INSERT ON customer_order
    FOR EACH ROW EXECUTE FUNCTION fn_require_active_stay_for_order();

-- RN-05: a stay cannot be completed while it has uncharged orders.
CREATE FUNCTION fn_prevent_checkout_with_uncharged_orders() RETURNS trigger AS $$
BEGIN
    IF NEW.status = 'COMPLETED' AND OLD.status = 'ACTIVE' AND EXISTS (
        SELECT 1 FROM customer_order
        WHERE stay_id = NEW.id AND status <> 'CANCELLED' AND charge_id IS NULL
    ) THEN
        RAISE EXCEPTION 'La estancia % tiene consumos sin cobrar', NEW.id USING ERRCODE = 'RN052';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_stay_uncharged_orders BEFORE UPDATE OF status ON stay
    FOR EACH ROW EXECUTE FUNCTION fn_prevent_checkout_with_uncharged_orders();


-- =====================================================================
-- V12: inventory
-- =====================================================================

-- Current stock of each product per branch.
CREATE TABLE inventory (
    branch_id INT NOT NULL REFERENCES branch (id),
    product_id INT NOT NULL REFERENCES product (id),
    stock INT NOT NULL DEFAULT 0 CHECK (stock >= 0),
    minimum_stock INT NOT NULL DEFAULT 0 CHECK (minimum_stock >= 0),
    PRIMARY KEY (branch_id, product_id)
);

CREATE INDEX idx_inventory_product ON inventory (product_id);

-- History of stock changes. The backend must also update inventory.stock
-- in the same transaction: saving a movement does not change the stock.
CREATE TABLE inventory_movement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL,
    product_id INT NOT NULL,
    type VARCHAR(10) NOT NULL CHECK (type IN ('ENTRY', 'EXIT', 'ADJUSTMENT')),
    quantity INT NOT NULL CHECK (quantity <> 0), -- positive for ENTRY, negative for EXIT
    order_item_id INT REFERENCES customer_order_item (id),
    user_id INT NOT NULL REFERENCES user_account (id),
    moved_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    note VARCHAR(200),
    FOREIGN KEY (branch_id, product_id) REFERENCES inventory (branch_id, product_id),
    CHECK ((type = 'ENTRY' AND quantity > 0) OR (type = 'EXIT' AND quantity < 0) OR type = 'ADJUSTMENT')
);

CREATE INDEX idx_inventory_movement_product_date ON inventory_movement (branch_id, product_id, moved_at);
CREATE INDEX idx_inventory_movement_order_item ON inventory_movement (order_item_id);
CREATE INDEX idx_inventory_movement_user ON inventory_movement (user_id);

-- Low-stock alerts. Stock values are a snapshot of the moment the alert was raised.
CREATE TABLE stock_alert (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL,
    product_id INT NOT NULL,
    stock INT NOT NULL,
    minimum_stock INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMPTZ,
    FOREIGN KEY (branch_id, product_id) REFERENCES inventory (branch_id, product_id)
);

CREATE INDEX idx_stock_alert_product ON stock_alert (branch_id, product_id);
CREATE INDEX idx_stock_alert_unresolved ON stock_alert (branch_id) WHERE NOT resolved;

-- Raise an alert when stock drops below the minimum, but do not repeat it
-- on every sale while the product is still below that same minimum.
CREATE FUNCTION fn_create_stock_alert() RETURNS trigger AS $$
BEGIN
    IF NEW.stock < NEW.minimum_stock
       AND (TG_OP = 'INSERT' OR OLD.stock >= OLD.minimum_stock OR NEW.minimum_stock <> OLD.minimum_stock) THEN
        INSERT INTO stock_alert (branch_id, product_id, stock, minimum_stock)
        VALUES (NEW.branch_id, NEW.product_id, NEW.stock, NEW.minimum_stock);
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_inventory_stock_alert AFTER INSERT OR UPDATE OF stock, minimum_stock ON inventory
    FOR EACH ROW EXECUTE FUNCTION fn_create_stock_alert();


-- =====================================================================
-- V13: system configuration
-- =====================================================================

-- Store global business-rule settings without associating them with a branch.
CREATE TABLE system_configuration (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_key VARCHAR(100) NOT NULL UNIQUE,
    configuration_value VARCHAR(255) NOT NULL
);

-- Seed the monthly visit discount threshold and percentage without replacing existing settings.
INSERT INTO system_configuration (configuration_key, configuration_value) VALUES
    ('monthly_visit_discount_min_visits', '5'),
    ('monthly_visit_discount_percentage', '10')
ON CONFLICT (configuration_key) DO NOTHING;

-- =====================================================================
-- V14: housekeeping and maintenance
-- =====================================================================

-- Room cleaning tasks.
CREATE TABLE cleaning_task (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    stay_id INT UNIQUE REFERENCES stay (id), -- one task per check-out
    housekeeper_id INT REFERENCES user_account (id),
    assigned_by INT REFERENCES user_account (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    assigned_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ, -- when the room is confirmed as ready
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    notes VARCHAR(300),
    -- Once assigned, a task must have a housekeeper
    CHECK (status IN ('PENDING', 'CANCELLED') OR housekeeper_id IS NOT NULL),
    CHECK (status <> 'COMPLETED' OR (started_at IS NOT NULL AND completed_at IS NOT NULL)),
    CHECK (completed_at IS NULL OR completed_at >= started_at)
);

-- A room can have only one open cleaning task at a time.
CREATE UNIQUE INDEX uq_cleaning_task_open_room ON cleaning_task (room_id)
    WHERE status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS');
CREATE INDEX idx_cleaning_task_room ON cleaning_task (room_id);
-- "My tasks" screen for each housekeeper.
CREATE INDEX idx_cleaning_task_housekeeper_status ON cleaning_task (housekeeper_id, status);
CREATE INDEX idx_cleaning_task_assigned_by ON cleaning_task (assigned_by);
-- Average cleaning time report.
CREATE INDEX idx_cleaning_task_completed_at ON cleaning_task (completed_at);

-- Faults reported in a room.
CREATE TABLE fault_report (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    reported_by INT NOT NULL REFERENCES user_account (id),
    reported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    description VARCHAR(500) NOT NULL,
    priority VARCHAR(6) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    status VARCHAR(15) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_REPAIR', 'RESOLVED')),
    resolved_by INT REFERENCES user_account (id),
    resolved_at TIMESTAMPTZ,
    resolution_notes VARCHAR(500),
    CHECK (status <> 'RESOLVED' OR resolved_at IS NOT NULL)
);

CREATE INDEX idx_fault_report_room_status ON fault_report (room_id, status);
CREATE INDEX idx_fault_report_reported_by ON fault_report (reported_by);
CREATE INDEX idx_fault_report_resolved_by ON fault_report (resolved_by);


-- =====================================================================
-- V15: audit log
-- =====================================================================

-- RN-08: record who changed what in the tables that affect money.
CREATE TABLE audit_log (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id INT REFERENCES user_account (id), -- NULL when the backend did not identify the user
    logged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    operation VARCHAR(10) NOT NULL CHECK (operation IN ('INSERT', 'UPDATE')),
    table_name VARCHAR(50) NOT NULL,
    record_id BIGINT NOT NULL,
    old_values JSONB,
    new_values JSONB
);

CREATE INDEX idx_audit_log_record ON audit_log (table_name, record_id);
CREATE INDEX idx_audit_log_logged_at ON audit_log (logged_at);
CREATE INDEX idx_audit_log_user ON audit_log (user_id);

-- The backend identifies the user inside each transaction with:
--   SELECT set_config('app.user_id', '<id>', true);
CREATE FUNCTION fn_write_audit_log() RETURNS trigger AS $$
DECLARE
    v_user_id INT := NULLIF(current_setting('app.user_id', TRUE), '')::INT;
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO audit_log (user_id, operation, table_name, record_id, new_values)
        VALUES (v_user_id, TG_OP, TG_TABLE_NAME, NEW.id, to_jsonb(NEW));
    ELSIF OLD IS DISTINCT FROM NEW THEN -- skip updates that change nothing
        INSERT INTO audit_log (user_id, operation, table_name, record_id, old_values, new_values)
        VALUES (v_user_id, TG_OP, TG_TABLE_NAME, NEW.id, to_jsonb(OLD), to_jsonb(NEW));
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- RN-08: records are voided, never deleted.
CREATE FUNCTION fn_prevent_delete() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'No se permite eliminar registros de %. Anule el registro en su lugar.', TG_TABLE_NAME
        USING ERRCODE = 'RN081';
END $$ LANGUAGE plpgsql;

DO $$
DECLARE
    t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY['rate', 'overtime_rate', 'cash_register_shift', 'cash_register_reopening',
                             'reservation', 'stay', 'charge', 'payment', 'customer_order', 'customer_order_item']
    LOOP
        EXECUTE format('CREATE TRIGGER %I AFTER INSERT OR UPDATE ON %I
                        FOR EACH ROW EXECUTE FUNCTION fn_write_audit_log()', 'trg_' || t || '_audit', t);
    END LOOP;

    -- rate and overtime_rate are left out: rates already used by a stay are protected
    -- by its foreign keys, and unused rates can still be removed.
    FOREACH t IN ARRAY ARRAY['cash_register_shift', 'cash_register_reopening', 'reservation', 'stay',
                             'charge', 'payment', 'customer_order', 'customer_order_item']
    LOOP
        EXECUTE format('CREATE TRIGGER %I BEFORE DELETE ON %I
                        FOR EACH ROW EXECUTE FUNCTION fn_prevent_delete()', 'trg_' || t || '_no_delete', t);
    END LOOP;
END $$;

-- The audit log itself only accepts new rows.
CREATE FUNCTION fn_protect_audit_log() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'La bitácora de auditoría no se puede modificar ni borrar' USING ERRCODE = 'RN082';
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_log_immutable BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION fn_protect_audit_log();


-- =====================================================================
-- V16: seed global pricing and reservation settings
-- =====================================================================

-- Seed configurable pricing and reservation rules without replacing existing settings.
INSERT INTO system_configuration (configuration_key, configuration_value) VALUES
    ('pricing_grace_period_minutes', '10'),
    ('pricing_overtime_interval_minutes', '15'),
    ('reservation_deposit_percentage', '30'),
    ('reservation_no_show_grace_period_minutes', '20')
ON CONFLICT (configuration_key) DO NOTHING;

-- =====================================================================
-- V17: operational rules
-- =====================================================================

-- Rules and indexes for tables created in earlier migrations.
-- Indexes that already exist there are not repeated.

-- These rules hold even if two users save at the same time: the second one fails.
-- A room can have only one pending reservation.
CREATE UNIQUE INDEX uq_reservation_pending_room ON reservation (room_id) WHERE status = 'PENDING';
-- A receptionist can have only one open cash register.
CREATE UNIQUE INDEX uq_cash_register_shift_open_user ON cash_register_shift (user_id) WHERE status = 'OPEN';

-- Alerts for stays about to end.
CREATE INDEX idx_stay_active_scheduled_end ON stay (scheduled_end_at) WHERE status = 'ACTIVE';
-- Pending reservations to release as no-show.
CREATE INDEX idx_reservation_pending_arrival ON reservation (expected_arrival_at) WHERE status = 'PENDING';

-- Reports filtered by date range.
CREATE INDEX idx_stay_check_in_at ON stay (check_in_at); -- occupancy, turnover, peak hours
CREATE INDEX idx_stay_customer_check_in ON stay (customer_id, check_in_at); -- RN-07: visits this month
CREATE INDEX idx_charge_charged_at ON charge (charged_at); -- income
CREATE INDEX idx_cash_register_shift_branch_opened ON cash_register_shift (branch_id, opened_at);
CREATE INDEX idx_room_status_history_room_date ON room_status_history (room_id, changed_at);

-- Allow only valid room status changes. The backend already saves status_since and
-- room_status_history, so this trigger must not write them again.
CREATE FUNCTION fn_validate_room_status_change() RETURNS trigger AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status AND NOT (
        (OLD.status = 'AVAILABLE' AND NEW.status IN ('RESERVED', 'OCCUPIED', 'MAINTENANCE'))
        OR (OLD.status = 'RESERVED' AND NEW.status IN ('AVAILABLE', 'OCCUPIED'))
        OR (OLD.status = 'OCCUPIED' AND NEW.status = 'CLEANING')
        OR (OLD.status = 'CLEANING' AND NEW.status IN ('AVAILABLE', 'MAINTENANCE'))
        OR (OLD.status = 'MAINTENANCE' AND NEW.status = 'AVAILABLE')
    ) THEN
        RAISE EXCEPTION 'Cambio de estado no permitido para la habitación %: % -> %',
            OLD.number, OLD.status, NEW.status USING ERRCODE = 'RM001';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_room_status_change BEFORE UPDATE OF status ON room
    FOR EACH ROW EXECUTE FUNCTION fn_validate_room_status_change();


-- =====================================================================
-- V18: settings and dashboard views
-- =====================================================================

-- Minutes before the end of a stay when the board shows the "expiring soon" alert.
-- Stored in system_configuration (V13) like the other configurable settings.
INSERT INTO system_configuration (configuration_key, configuration_value) VALUES
    ('shift_alert_minutes', '15')
ON CONFLICT (configuration_key) DO NOTHING;

-- Read a setting as a number. Returns NULL if the key does not exist.
CREATE FUNCTION fn_numeric_configuration(p_key VARCHAR) RETURNS NUMERIC AS $$
    SELECT configuration_value::NUMERIC FROM system_configuration WHERE configuration_key = p_key;
$$ LANGUAGE sql STABLE;

-- RN-07: hide the plate from roles other than reception and management (P123ABC -> P***ABC).
CREATE FUNCTION fn_mask_license_plate(p_plate VARCHAR) RETURNS VARCHAR AS $$
    SELECT CASE
        WHEN p_plate IS NULL THEN NULL
        WHEN length(p_plate) <= 4 THEN repeat('*', length(p_plate))
        ELSE left(p_plate, 1) || repeat('*', length(p_plate) - 4) || right(p_plate, 3)
    END;
$$ LANGUAGE sql IMMUTABLE;

-- Real-time board: one row per active room, with its current stay and pending reservation.
-- license_plate is the full plate: use masked_license_plate for roles that must not see it.
CREATE VIEW v_room_board AS
SELECT r.id AS room_id,
       r.branch_id,
       b.name AS branch_name,
       r.number,
       r.garage_number,
       rt.name AS room_type,
       r.status,
       r.status_since,
       r.maintenance_note,
       s.id AS stay_id,
       c.license_plate,
       fn_mask_license_plate(c.license_plate) AS masked_license_plate,
       ss.code AS stay_shift_code,
       s.check_in_at,
       s.scheduled_end_at,
       round(EXTRACT(EPOCH FROM (s.scheduled_end_at - now())) / 60) AS remaining_minutes,
       CASE
           WHEN s.id IS NULL THEN NULL
           WHEN now() > s.scheduled_end_at THEN 'EXPIRED'
           WHEN s.scheduled_end_at - now()
                <= make_interval(mins => fn_numeric_configuration('shift_alert_minutes')::INT) THEN 'EXPIRING_SOON'
           ELSE 'ON_TIME'
       END AS shift_alert,
       rv.expected_arrival_at
FROM room r
JOIN branch b ON b.id = r.branch_id
JOIN room_type rt ON rt.id = r.room_type_id
LEFT JOIN stay s ON s.room_id = r.id AND s.status = 'ACTIVE'
LEFT JOIN customer c ON c.id = s.customer_id
LEFT JOIN stay_shift ss ON ss.id = s.stay_shift_id
LEFT JOIN reservation rv ON rv.room_id = r.id AND rv.status = 'PENDING'
WHERE r.active;

-- Rates in force today, with their overtime rate and before any weekday surcharge.
-- "Today" follows the time zone of the database session.
CREATE VIEW v_current_rate AS
SELECT ra.id AS rate_id,
       rt.id AS room_type_id,
       rt.name AS room_type,
       ss.id AS stay_shift_id,
       ss.code AS stay_shift_code,
       ra.amount,
       ot.id AS overtime_rate_id,
       ot.hourly_amount AS overtime_hourly_amount
FROM rate ra
JOIN room_type rt ON rt.id = ra.room_type_id
JOIN stay_shift ss ON ss.id = ra.stay_shift_id
JOIN overtime_rate ot ON ot.room_type_id = rt.id
    AND CURRENT_DATE >= ot.valid_from AND (ot.valid_until IS NULL OR CURRENT_DATE <= ot.valid_until)
WHERE CURRENT_DATE >= ra.valid_from AND (ra.valid_until IS NULL OR CURRENT_DATE <= ra.valid_until);


-- =====================================================================
-- V19: seed payment methods
-- =====================================================================

-- Initial methods documented for simulated payments.
INSERT INTO payment_method (code, name, is_cash)
VALUES
    ('CASH', 'Efectivo', TRUE),
    ('CARD', 'Tarjeta', FALSE),
    ('TRANSFER', 'Transferencia', FALSE)
ON CONFLICT (code) DO NOTHING;

-- =====================================================================
-- V20: inventory order exit uniqueness
-- =====================================================================

-- An order item may deduct stock only once. Cancellation returns, when implemented,
-- must be separate compensating ENTRY movements, never deletion of its original exit.
CREATE UNIQUE INDEX uq_inventory_movement_order_exit ON inventory_movement (order_item_id)
    WHERE type = 'EXIT' AND order_item_id IS NOT NULL;


-- =====================================================================
-- V21: seed staff shifts
-- =====================================================================

INSERT INTO staff_shift (name, start_time, end_time)
VALUES
    ('MORNING', '06:00', '14:00'),
    ('AFTERNOON', '14:00', '22:00'),
    ('NIGHT', '22:00', '06:00')
ON CONFLICT (name) DO NOTHING;

-- =====================================================================
-- V22: reservation payment refunds
-- =====================================================================

CREATE TABLE payment_refund (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id INT NOT NULL REFERENCES payment (id),
    reference VARCHAR(40) NOT NULL UNIQUE,
    cash_register_shift_id INT NOT NULL REFERENCES cash_register_shift (id),
    payment_method_id SMALLINT NOT NULL REFERENCES payment_method (id),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    user_id INT NOT NULL REFERENCES user_account (id),
    refunded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_payment_refund_payment ON payment_refund (payment_id);
CREATE INDEX idx_payment_refund_cash_register ON payment_refund (cash_register_shift_id);
CREATE INDEX idx_payment_refund_method ON payment_refund (payment_method_id);

CREATE TRIGGER trg_payment_refund_audit AFTER INSERT OR UPDATE ON payment_refund
    FOR EACH ROW EXECUTE FUNCTION fn_write_audit_log();

CREATE TRIGGER trg_payment_refund_no_delete BEFORE DELETE ON payment_refund
    FOR EACH ROW EXECUTE FUNCTION fn_prevent_delete();

COMMIT;
