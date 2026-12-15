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