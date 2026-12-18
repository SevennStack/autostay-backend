-- Staff shift assigned to each branch employee (receptionist, housekeeper, kitchen).
-- Optional: administrators and managers do not work a fixed shift.
ALTER TABLE user_account ADD COLUMN staff_shift_id SMALLINT REFERENCES staff_shift (id);
CREATE INDEX idx_user_account_staff_shift ON user_account (staff_shift_id);

-- Shift hours are edited by the administrator; a shift cannot start and end at the same time.
ALTER TABLE staff_shift ADD CONSTRAINT staff_shift_distinct_times CHECK (start_time <> end_time);
CREATE TRIGGER trg_staff_shift_audit AFTER INSERT OR UPDATE ON staff_shift
    FOR EACH ROW EXECUTE FUNCTION fn_write_audit_log();

-- Demo accounts from V23/V25 (100 % fictitious): real-looking names instead of "Recepcionista Mañana (Suc. 1)",
-- and the shift each one already works in the seeded cash registers. Only rows that still have the seeded
-- name are touched, so accounts renamed by hand keep their data.
UPDATE user_account u
SET full_name = demo.full_name,
    staff_shift_id = (SELECT id FROM staff_shift WHERE name = demo.shift)
FROM (VALUES
    ('recep1m', 'Recepcionista Mañana (Suc. 1)', 'Ana Lucía Pérez', 'MORNING'),
    ('recep1t', 'Recepcionista Tarde (Suc. 1)', 'Jorge Méndez', 'AFTERNOON'),
    ('recep1n', 'Recepcionista Noche (Suc. 1)', 'Sofía Ramírez', 'NIGHT'),
    ('camarera1a', 'Camarera A (Suc. 1)', 'María José Gómez', 'MORNING'),
    ('camarera1b', 'Camarera B (Suc. 1)', 'Rosa Elena Cifuentes', 'AFTERNOON'),
    ('cocina1', 'Cocina (Suc. 1)', 'Luis Fernando Aguilar', 'MORNING'),
    ('recep2m', 'Recepcionista Mañana (Suc. 2)', 'Daniela Morales', 'MORNING'),
    ('recep2t', 'Recepcionista Tarde (Suc. 2)', 'Kevin Estrada', 'AFTERNOON'),
    ('recep2n', 'Recepcionista Noche (Suc. 2)', 'Gabriela Chávez', 'NIGHT'),
    ('camarera2a', 'Camarera A (Suc. 2)', 'Lucía Hernández', 'MORNING'),
    ('camarera2b', 'Camarera B (Suc. 2)', 'Marta Juárez', 'AFTERNOON'),
    ('cocina2', 'Cocina (Suc. 2)', 'Pedro Sánchez', 'MORNING'),
    ('recep3m', 'Recepcionista Mañana (Suc. 3)', 'Andrea Castillo', 'MORNING'),
    ('recep3t', 'Recepcionista Tarde (Suc. 3)', 'Diego Rodas', 'AFTERNOON'),
    ('recep3n', 'Recepcionista Noche (Suc. 3)', 'Fernanda López', 'NIGHT'),
    ('camarera3a', 'Camarera A (Suc. 3)', 'Carmen Reyes', 'MORNING'),
    ('camarera3b', 'Camarera B (Suc. 3)', 'Elena Barrios', 'AFTERNOON'),
    ('cocina3', 'Cocina (Suc. 3)', 'Miguel Ángel Ortiz', 'MORNING')
) AS demo(username, seeded_name, full_name, shift)
WHERE u.username = demo.username AND u.full_name = demo.seeded_name;

UPDATE user_account u
SET full_name = demo.full_name
FROM (VALUES
    ('gerente', 'Carlos Gerente Prueba', 'Roberto Figueroa'),
    ('gerente1', 'Gerente de sucursal - %', 'Patricia Velásquez'),
    ('gerente2', 'Gerente de sucursal - %', 'Héctor Monzón'),
    ('gerente3', 'Gerente de sucursal - %', 'Claudia Orellana')
) AS demo(username, seeded_name, full_name)
WHERE u.username = demo.username AND u.full_name LIKE demo.seeded_name;
