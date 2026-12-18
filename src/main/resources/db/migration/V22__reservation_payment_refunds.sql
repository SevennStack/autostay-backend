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