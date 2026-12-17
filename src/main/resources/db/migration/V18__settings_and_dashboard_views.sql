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
