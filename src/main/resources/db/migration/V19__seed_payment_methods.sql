-- Initial methods documented for simulated payments.
INSERT INTO payment_method (code, name, is_cash)
VALUES
    ('CASH', 'Efectivo', TRUE),
    ('CARD', 'Tarjeta', FALSE),
    ('TRANSFER', 'Transferencia', FALSE)
ON CONFLICT (code) DO NOTHING;