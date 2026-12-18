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
