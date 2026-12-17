INSERT INTO staff_shift (name, start_time, end_time)
VALUES
    ('MORNING', '06:00', '14:00'),
    ('AFTERNOON', '14:00', '22:00'),
    ('NIGHT', '22:00', '06:00')
ON CONFLICT (name) DO NOTHING;