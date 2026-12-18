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
