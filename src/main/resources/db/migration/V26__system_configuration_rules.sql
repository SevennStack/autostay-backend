-- Turn the global settings into manageable rules. Each setting gets what the administrator screen needs to
-- name, group, sort, describe and validate it (until now fixed in the frontend), and every change to
-- the table is audited (RN-08).
--
-- The columns are nullable (except sort_order and active, which have defaults) so a row inserted with just
-- a key and a value keeps working; such a row has no name and is not listed as a rule.
ALTER TABLE system_configuration
    ADD COLUMN description VARCHAR(255),
    ADD COLUMN name VARCHAR(100),
    ADD COLUMN group_name VARCHAR(60),
    ADD COLUMN unit VARCHAR(20),
    ADD COLUMN min_value INT,
    ADD COLUMN max_value INT,
    ADD COLUMN reference VARCHAR(30),
    ADD COLUMN sort_order INT NOT NULL DEFAULT 0,
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

-- A named rule needs everything the screen and the range check rely on.
ALTER TABLE system_configuration ADD CONSTRAINT ck_system_configuration_rule
    CHECK (name IS NULL OR (group_name IS NOT NULL AND unit IS NOT NULL
                            AND min_value IS NOT NULL AND max_value IS NOT NULL AND min_value <= max_value));

-- Display text is stored in Spanish in the database, like the other catalog names (role, payment_method,
-- stay_shift).
COMMENT ON COLUMN system_configuration.description IS 'Spanish help text shown to administrators.';
COMMENT ON COLUMN system_configuration.name IS 'Spanish label shown to administrators; NULL for a row that is not a managed rule.';
COMMENT ON COLUMN system_configuration.group_name IS 'Section of the settings screen that holds the rule.';
COMMENT ON COLUMN system_configuration.reference IS 'Business rule the setting comes from (RN-02, ...); only seeded.';
COMMENT ON COLUMN system_configuration.active IS 'FALSE hides a rule created by an administrator; rules the system reads cannot be deactivated.';

-- Fill in the seven settings the system reads, with the text, group, unit and range the screen had fixed.
UPDATE system_configuration AS configuration
SET description = seed.description, name = seed.name, group_name = seed.group_name, unit = seed.unit,
    min_value = seed.min_value, max_value = seed.max_value, reference = seed.reference,
    sort_order = seed.sort_order
FROM (VALUES
    ('pricing_grace_period_minutes',
     'Minutos después del fin del turno en los que todavía no se cobra tiempo extra.',
     'Tolerancia al vencer el turno', 'Tiempo extra', 'min', 1, 60, 'RN-02', 10),
    ('pricing_overtime_interval_minutes',
     'Pasada la tolerancia, el excedente se cobra en fracciones de este tamaño, redondeando hacia arriba.',
     'Fracción de cobro', 'Tiempo extra', 'min', 1, 60, 'RN-02', 20),
    ('reservation_deposit_percentage',
     'Porcentaje del monto estimado que se cobra al reservar.',
     'Anticipo', 'Reservas', '%', 0, 100, 'RN-04', 30),
    ('reservation_no_show_grace_period_minutes',
     'Si el cliente no llega en estos minutos después de la hora pactada, la reserva se cancela y el anticipo se retiene.',
     'Espera antes de liberar', 'Reservas', 'min', 1, 240, 'RN-04', 40),
    ('monthly_visit_discount_min_visits',
     'Número de visita en el mismo mes a partir del cual el cliente recibe el descuento.',
     'Visita desde la que aplica', 'Clientes frecuentes', 'visita', 1, 100, 'RN-07', 50),
    ('monthly_visit_discount_percentage',
     'Se aplica sobre el turno y el tiempo extra; los consumos no tienen descuento.',
     'Descuento', 'Clientes frecuentes', '%', 0, 100, 'RN-07', 60),
    ('shift_alert_minutes',
     'Minutos antes del fin del turno en que la habitación se marca en el tablero.',
     'Aviso de turno por vencer', 'Tablero', 'min', 1, 120, 'Módulo 3', 70)
) AS seed(configuration_key, description, name, group_name, unit, min_value, max_value, reference, sort_order)
WHERE configuration.configuration_key = seed.configuration_key;

-- RN-08: record who changes a setting. The deposit, the visit discount and the overtime tolerance live here
-- and affect money. Same audit function as the other money tables (V15): the backend sets app.user_id in the
-- transaction, and an UPDATE that changes nothing writes no row. Created after the fill-in above, so this
-- migration is not recorded as a change made by a user.
CREATE TRIGGER trg_system_configuration_audit AFTER INSERT OR UPDATE ON system_configuration
    FOR EACH ROW EXECUTE FUNCTION fn_write_audit_log();
