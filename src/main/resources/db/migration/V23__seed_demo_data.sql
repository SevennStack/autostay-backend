-- =====================================================================
--  AutoStay - Datos de prueba (100 % ficticios), adaptados de DB/02_datos_prueba.sql
--
--  Ya sembrado por migraciones anteriores y que aquí NO se repite:
--    roles (V1/V4), tipos de habitación (V9), turnos de estancia, recargos y
--    tarifas (V10), configuración de reglas (V13/V16/V18), métodos de pago (V19),
--    turnos de personal (V21), la sucursal "Sucursal Central" y el usuario admin (V1).
--
--  Lo que agrega esta migración:
--    * 2 sucursales más (3 en total) y 12 habitaciones por sucursal
--      (101-106 Estándar, 107-110 Jacuzzi, 111-112 Suite)
--    * Usuarios por sucursal S = 1, 2, 3 (contraseña de todos: AutoStay2026):
--        gerente, recep{S}m / recep{S}t / recep{S}n, camarera{S}a / camarera{S}b, cocina{S}
--      (admin conserva su contraseña original de V1)
--    * 15 productos en 4 categorías, inventario por sucursal con entrada inicial
--    * 500 clientes con placa ficticia + 100 códigos anónimos
--    * Historial de 14 días: cajas cerradas con cuadre, reservas (cumplidas y no-show),
--      estancias, pedidos, cobros, pagos, limpiezas, historial de estados y fallas
--    * Estado "en vivo" en la sucursal 1, relativo al momento en que se aplica la migración
--
--  Todos los cálculos de cobro siguen las mismas reglas del backend (BillingUseCase):
--  tolerancia, fracciones, recargo, descuento por visitas y anticipo leídos de system_configuration.
-- =====================================================================

-- Solo para esta transacción: fechas en hora de Guatemala y datos aleatorios reproducibles.
SELECT set_config('TimeZone', 'America/Guatemala', TRUE);
SELECT setseed(0.201832053);

-- Sucursales de la demo. idx = número de sucursal usado en los usernames.
CREATE TEMP TABLE seed_branch (idx INT PRIMARY KEY, branch_id INT NOT NULL) ON COMMIT DROP;

INSERT INTO branch (name, address, phone) VALUES
    ('AutoStay Los Pinos', 'Calzada Imaginaria 12-40, Zona 7', '77000002'),
    ('AutoStay Valle Sur', 'Anillo Periférico Inventado 8-15, Zona 11', '77000003')
ON CONFLICT (name) DO NOTHING;

INSERT INTO seed_branch (idx, branch_id)
SELECT v.idx, b.id
FROM (VALUES (1, 'Sucursal Central'), (2, 'AutoStay Los Pinos'), (3, 'AutoStay Valle Sur')) v(idx, name)
JOIN branch b ON b.name = v.name;

-- ---------------------------------------------------------------------
-- Habitaciones (12 por sucursal)
-- ---------------------------------------------------------------------
INSERT INTO room (branch_id, room_type_id, number, garage_number)
SELECT sb.branch_id, rt.id, (100 + n)::TEXT, 'G' || lpad(n::TEXT, 2, '0')
FROM seed_branch sb
CROSS JOIN generate_series(1, 12) n
JOIN room_type rt ON rt.name = CASE WHEN n <= 6 THEN 'Estándar' WHEN n <= 10 THEN 'Jacuzzi' ELSE 'Suite' END
ORDER BY sb.idx, n
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------------
-- Usuarios (un solo hash bcrypt de AutoStay2026, mismo costo que la app)
-- ---------------------------------------------------------------------
CREATE TEMP TABLE seed_password ON COMMIT DROP AS
SELECT crypt('AutoStay2026', gen_salt('bf', 12)) AS hash;

INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
SELECT 'Carlos Gerente Prueba', 'gerente', p.hash, r.id, NULL
FROM seed_password p JOIN role r ON r.name = 'Gerente'
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
SELECT u.full_name || ' (Suc. ' || sb.idx || ')', u.prefix || sb.idx || u.suffix, p.hash, r.id, sb.branch_id
FROM seed_branch sb
CROSS JOIN seed_password p
CROSS JOIN (VALUES ('Recepcionista Mañana', 'recep', 'm', 'Recepcionista', 1),
                   ('Recepcionista Tarde', 'recep', 't', 'Recepcionista', 2),
                   ('Recepcionista Noche', 'recep', 'n', 'Recepcionista', 3),
                   ('Camarera A', 'camarera', 'a', 'Camarera', 4),
                   ('Camarera B', 'camarera', 'b', 'Camarera', 5),
                   ('Cocina', 'cocina', '', 'Cocina', 6)) u(full_name, prefix, suffix, role_name, ord)
JOIN role r ON r.name = u.role_name
ORDER BY sb.idx, u.ord
ON CONFLICT (username) DO NOTHING;

-- ---------------------------------------------------------------------
-- Productos e inventario
-- ---------------------------------------------------------------------
INSERT INTO product_category (name) VALUES ('Bebidas'), ('Snacks'), ('Comida'), ('Amenidades')
ON CONFLICT (name) DO NOTHING;

INSERT INTO product (category_id, name, price, requires_kitchen)
SELECT c.id, v.name, v.price, v.kitchen
FROM (VALUES ('Bebidas', 'Agua pura 600 ml', 10, FALSE), ('Bebidas', 'Gaseosa lata', 12, FALSE),
             ('Bebidas', 'Cerveza nacional', 20, FALSE), ('Bebidas', 'Jugo natural', 18, TRUE),
             ('Bebidas', 'Café americano', 12, TRUE),
             ('Snacks', 'Papalinas', 10, FALSE), ('Snacks', 'Chocolate', 12, FALSE), ('Snacks', 'Manías', 8, FALSE),
             ('Comida', 'Club sándwich', 45, TRUE), ('Comida', 'Hamburguesa con papas', 55, TRUE),
             ('Comida', 'Nachos con queso', 40, TRUE), ('Comida', 'Desayuno chapín', 50, TRUE),
             ('Amenidades', 'Kit de higiene', 25, FALSE), ('Amenidades', 'Toalla adicional', 15, FALSE),
             ('Amenidades', 'Cargador de teléfono (préstamo)', 10, FALSE)) v(category, name, price, kitchen)
JOIN product_category c ON c.name = v.category
ON CONFLICT (name) DO NOTHING;

-- Inventario de cada producto en cada sucursal de la demo: entrada de 250 unidades hace 15 días.
DO $$
DECLARE
    v_admin INT := (SELECT id FROM user_account WHERE username = 'admin');
    r RECORD;
BEGIN
    PERFORM set_config('app.user_id', v_admin::TEXT, TRUE);
    FOR r IN
        INSERT INTO inventory (branch_id, product_id, stock, minimum_stock)
        SELECT sb.branch_id, p.id, 0, 0 FROM seed_branch sb CROSS JOIN product p
        ON CONFLICT (branch_id, product_id) DO NOTHING
        RETURNING branch_id, product_id
    LOOP
        INSERT INTO inventory_movement (branch_id, product_id, type, quantity, user_id, moved_at, note)
        VALUES (r.branch_id, r.product_id, 'ENTRY', 250, v_admin, (CURRENT_DATE - 15) + TIME '08:00',
                'Inventario inicial');
        UPDATE inventory SET stock = 250, minimum_stock = 20
         WHERE branch_id = r.branch_id AND product_id = r.product_id;
    END LOOP;
END $$;

-- ---------------------------------------------------------------------
-- Clientes: 500 placas ficticias (P + 3 dígitos + 3 letras) + 100 códigos anónimos
-- ---------------------------------------------------------------------
INSERT INTO customer (license_plate, created_at)
SELECT 'P' || ((n * 37) % 900 + 100)::TEXT
           || chr(65 + (n * 3) % 26) || chr(65 + (n * 7) % 26) || chr(65 + (n * 11) % 26),
       CURRENT_DATE - 30
FROM generate_series(1, 500) n
ON CONFLICT DO NOTHING;

INSERT INTO customer (anonymous_code, created_at)
SELECT 'ANON-' || lpad(n::TEXT, 4, '0'), CURRENT_DATE - 30
FROM generate_series(1, 100) n
ON CONFLICT DO NOTHING;

-- =====================================================================
-- HISTORIAL DE 14 DÍAS
-- =====================================================================
DO $$
DECLARE
    -- Reglas de negocio configuradas (mismas claves que usa el backend)
    c_grace        INT     := fn_numeric_configuration('pricing_grace_period_minutes')::INT;
    c_interval     INT     := fn_numeric_configuration('pricing_overtime_interval_minutes')::INT;
    c_deposit_pct  NUMERIC := fn_numeric_configuration('reservation_deposit_percentage');
    c_no_show_min  INT     := fn_numeric_configuration('reservation_no_show_grace_period_minutes')::INT;
    c_min_visits   INT     := fn_numeric_configuration('monthly_visit_discount_min_visits')::INT;
    c_discount_pct NUMERIC := fn_numeric_configuration('monthly_visit_discount_percentage');

    v_admin    INT := (SELECT id FROM user_account WHERE username = 'admin');
    v_manager  INT := (SELECT id FROM user_account WHERE username = 'gerente');
    m_cash     SMALLINT := (SELECT id FROM payment_method WHERE code = 'CASH');
    m_card     SMALLINT := (SELECT id FROM payment_method WHERE code = 'CARD');
    m_transfer SMALLINT := (SELECT id FROM payment_method WHERE code = 'TRANSFER');
    v_customers INT[] := ARRAY(SELECT id FROM customer
                               WHERE license_plate ~ '^P[0-9]{3}[A-Z]{3}$' OR anonymous_code LIKE 'ANON-%'
                               ORDER BY id);

    v_start       TIMESTAMPTZ := (CURRENT_DATE - 14) + TIME '06:00';
    v_window_end  TIMESTAMPTZ := (CURRENT_DATE - 1) + TIME '21:30';

    d DATE; v_br RECORD; sh RECORD; h RECORD; p RECORD;
    t TIMESTAMPTZ; v_free_since TIMESTAMPTZ;
    v_check_in TIMESTAMPTZ; v_end TIMESTAMPTZ; v_check_out TIMESTAMPTZ;
    v_shift RECORD; v_rate RECORD; v_ot RECORD;
    v_surcharge NUMERIC; v_shift_price NUMERIC; v_ot_minutes INT; v_ot_intervals INT; v_ot_charge NUMERIC;
    v_consumption NUMERIC; v_visits INT; v_discount_pct NUMERIC; v_discount NUMERIC;
    v_deposit NUMERIC; v_total NUMERIC; v_cash_part NUMERIC;
    v_customer INT; v_stay INT; v_charge INT; v_order INT; v_item INT; v_qty INT;
    v_reg_in RECORD; v_reg_out RECORD; v_reg_res RECORD;
    v_reservation INT; v_arrival TIMESTAMPTZ; v_res_created TIMESTAMPTZ;
    v_kitchen INT; v_housekeeper INT; v_suffix TEXT;
    v_clean_start TIMESTAMPTZ; v_clean_end TIMESTAMPTZ; v_clean_minutes INT;
    v_r NUMERIC;
    -- Las cajas creadas aquí tienen id mayor a este; así el cuadre no toca cajas existentes.
    v_last_register_before INT := (SELECT COALESCE(max(id), 0) FROM cash_register_shift);
BEGIN
    PERFORM set_config('app.user_id', v_admin::TEXT, TRUE);

    -- 1) Una caja por recepcionista y turno de personal. Se insertan ya cerradas;
    --    el cuadre real se calcula al final con los pagos en efectivo.
    FOR d IN SELECT generate_series(CURRENT_DATE - 14, CURRENT_DATE - 1, INTERVAL '1 day')::DATE LOOP
        FOR v_br IN SELECT * FROM seed_branch ORDER BY idx LOOP
            FOR sh IN SELECT * FROM staff_shift ORDER BY start_time LOOP
                CONTINUE WHEN sh.name = 'NIGHT' AND d = CURRENT_DATE - 1;
                INSERT INTO cash_register_shift (branch_id, user_id, staff_shift_id, opened_at, opening_amount,
                                                 status, closed_at, closed_by, expected_cash, declared_cash)
                SELECT v_br.branch_id, u.id, sh.id, d + sh.start_time, 500, 'CLOSED',
                       d + sh.end_time + CASE WHEN sh.end_time < sh.start_time THEN INTERVAL '1 day'
                                              ELSE INTERVAL '0' END,
                       u.id, 500, 500
                FROM user_account u
                WHERE u.username = 'recep' || v_br.idx
                      || CASE sh.name WHEN 'MORNING' THEN 'm' WHEN 'AFTERNOON' THEN 't' ELSE 'n' END;
            END LOOP;
        END LOOP;
    END LOOP;

    -- 2) Línea de tiempo de cada habitación de la demo
    FOR h IN SELECT r.*, sb.idx AS branch_idx
             FROM room r JOIN seed_branch sb ON sb.branch_id = r.branch_id
             WHERE r.active ORDER BY r.id LOOP
        SELECT u.id INTO v_kitchen FROM user_account u WHERE u.username = 'cocina' || h.branch_idx;
        v_free_since := v_start;
        t := v_start + (random() * 120)::INT * INTERVAL '1 minute';
        LOOP
            -- Turno elegido (más estancias cortas; noche solo si llega entre 20:00 y 23:59)
            v_r := random();
            IF EXTRACT(HOUR FROM t) BETWEEN 20 AND 23 AND v_r < 0.45 THEN
                SELECT * INTO v_shift FROM stay_shift WHERE code = 'NIGHT';
                v_check_in := GREATEST(t, date_trunc('day', t) + INTERVAL '21 hours 30 minutes');
                v_end      := date_trunc('day', t) + INTERVAL '1 day 6 hours';
            ELSE
                SELECT * INTO v_shift FROM stay_shift
                 WHERE code = CASE WHEN v_r < 0.50 THEN '3H' WHEN v_r < 0.82 THEN '6H' ELSE '12H' END;
                v_check_in := t;
                v_end      := t + v_shift.duration_minutes * INTERVAL '1 minute';
            END IF;

            -- Salida: 65 % dentro de la tolerancia, 35 % con tiempo extra
            IF random() < 0.65 THEN
                v_check_out := v_end - (random() * 40)::INT * INTERVAL '1 minute'
                                     + (random() * c_grace)::INT * INTERVAL '1 minute';
            ELSE
                v_check_out := v_end + (c_grace + 1 + (random() * 70)::INT) * INTERVAL '1 minute';
            END IF;
            EXIT WHEN v_check_out > v_window_end;

            SELECT * INTO v_reg_in FROM cash_register_shift
             WHERE branch_id = h.branch_id AND v_check_in >= opened_at AND v_check_in < closed_at;
            SELECT * INTO v_reg_out FROM cash_register_shift
             WHERE branch_id = h.branch_id AND v_check_out >= opened_at AND v_check_out < closed_at;
            EXIT WHEN v_reg_in.id IS NULL OR v_reg_out.id IS NULL;

            -- Cliente (sesgo hacia los primeros para que existan clientes frecuentes, RN-07)
            v_customer := v_customers[1 + floor(power(random(), 1.8) * array_length(v_customers, 1))::INT];

            -- Tarifa vigente y recargo por día (RN-01)
            SELECT * INTO v_rate FROM rate
             WHERE room_type_id = h.room_type_id AND stay_shift_id = v_shift.id
             ORDER BY valid_from DESC LIMIT 1;
            SELECT * INTO v_ot FROM overtime_rate
             WHERE room_type_id = h.room_type_id ORDER BY valid_from DESC LIMIT 1;
            v_surcharge := COALESCE((SELECT percentage FROM surcharge_day
                                      WHERE iso_day = EXTRACT(ISODOW FROM v_check_in)), 0);
            v_shift_price := round(v_rate.amount * (1 + v_surcharge / 100), 2);

            -- Reserva previa (RN-04): 3 % no-show, 6 % cumplida. Se crea cuando la habitación
            -- ya estaba disponible y la caja de ese momento cobra el anticipo con tarjeta.
            v_reservation := NULL; v_deposit := 0;
            v_r := random();
            IF v_r < 0.09 THEN
                v_arrival := CASE WHEN v_r < 0.03 THEN v_check_in
                                  ELSE v_check_in - (random() * 10)::INT * INTERVAL '1 minute' END;
                v_res_created := GREATEST(v_free_since, v_arrival - INTERVAL '45 minutes');
                SELECT * INTO v_reg_res FROM cash_register_shift
                 WHERE branch_id = h.branch_id AND v_res_created >= opened_at AND v_res_created < closed_at;
                IF v_res_created <= v_arrival - INTERVAL '10 minutes' AND v_reg_res.id IS NOT NULL THEN
                    INSERT INTO reservation (room_id, customer_id, stay_shift_id, user_id, created_at,
                                             expected_arrival_at, estimated_amount, deposit_percentage,
                                             deposit_amount, status, deposit_retained, closed_at)
                    VALUES (h.id, v_customer, v_shift.id, v_reg_res.user_id, v_res_created, v_arrival,
                            v_shift_price, c_deposit_pct, round(v_shift_price * c_deposit_pct / 100, 2),
                            CASE WHEN v_r < 0.03 THEN 'NO_SHOW' ELSE 'FULFILLED' END, v_r < 0.03,
                            CASE WHEN v_r < 0.03 THEN v_arrival + c_no_show_min * INTERVAL '1 minute'
                                 ELSE v_check_in END)
                    RETURNING id, deposit_amount INTO v_reservation, v_deposit;
                    INSERT INTO payment (cash_register_shift_id, payment_method_id, reservation_id, amount,
                                         reference, user_id, paid_at)
                    VALUES (v_reg_res.id, m_card, v_reservation, v_deposit,
                            'SIM-' || lpad((random() * 999999)::INT::TEXT, 6, '0'), v_reg_res.user_id,
                            v_res_created);
                    INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
                    VALUES (h.id, 'AVAILABLE', 'RESERVED', v_reg_res.user_id, v_res_created);

                    IF v_r < 0.03 THEN
                        -- No se presentó: el anticipo queda retenido y la habitación se libera
                        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
                        VALUES (h.id, 'RESERVED', 'AVAILABLE', NULL,
                                v_arrival + c_no_show_min * INTERVAL '1 minute');
                        v_free_since := v_arrival + c_no_show_min * INTERVAL '1 minute';
                        t := v_free_since + (5 + (random() * 60)::INT) * INTERVAL '1 minute';
                        CONTINUE;
                    END IF;
                ELSE
                    v_deposit := 0;
                END IF;
            END IF;

            -- Check-in
            INSERT INTO stay (room_id, customer_id, stay_shift_id, reservation_id, check_in_user_id, check_in_at,
                              scheduled_end_at, rate_id, overtime_rate_id, surcharge_percentage)
            VALUES (h.id, v_customer, v_shift.id, v_reservation, v_reg_in.user_id, v_check_in, v_end,
                    v_rate.id, v_ot.id, v_surcharge)
            RETURNING id INTO v_stay;
            INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
            VALUES (h.id, CASE WHEN v_reservation IS NULL THEN 'AVAILABLE' ELSE 'RESERVED' END, 'OCCUPIED',
                    v_reg_in.user_id, v_check_in);

            -- Pedidos (35 % de las estancias); el stock se descuenta al registrar el pedido
            IF random() < 0.35 THEN
                INSERT INTO customer_order (stay_id, registered_by, origin, status, ordered_at, delivered_by,
                                            delivered_at)
                VALUES (v_stay, v_reg_in.user_id, CASE WHEN random() < 0.6 THEN 'ROOM' ELSE 'RECEPTION' END,
                        'DELIVERED', v_check_in + INTERVAL '20 minutes', v_kitchen,
                        v_check_in + INTERVAL '38 minutes')
                RETURNING id INTO v_order;
                FOR p IN SELECT * FROM product WHERE active ORDER BY random() LIMIT 1 + floor(random() * 3)::INT LOOP
                    v_qty := 1 + floor(random() * 2)::INT;
                    INSERT INTO customer_order_item (order_id, product_id, quantity, unit_price)
                    VALUES (v_order, p.id, v_qty, p.price) RETURNING id INTO v_item;
                    INSERT INTO inventory_movement (branch_id, product_id, type, quantity, order_item_id, user_id,
                                                    moved_at, note)
                    VALUES (h.branch_id, p.id, 'EXIT', -v_qty, v_item, v_reg_in.user_id,
                            v_check_in + INTERVAL '20 minutes', 'Pedido #' || v_order);
                    UPDATE inventory SET stock = stock - v_qty
                     WHERE branch_id = h.branch_id AND product_id = p.id;
                END LOOP;
            END IF;

            -- Cobro: mismas reglas que BillingUseCase (RN-01, RN-02, RN-05, RN-07)
            v_ot_minutes := GREATEST(0, floor(EXTRACT(EPOCH FROM (v_check_out - v_end)) / 60))::INT;
            IF v_check_out > v_end + c_grace * INTERVAL '1 minute' THEN
                v_ot_intervals := ceil(EXTRACT(EPOCH FROM (v_check_out - v_end)) / 60 / c_interval)::INT;
                v_ot_charge := round(v_ot.hourly_amount * (1 + v_surcharge / 100) * v_ot_intervals * c_interval / 60, 2);
            ELSE
                v_ot_intervals := 0; v_ot_charge := 0;
            END IF;
            SELECT COALESCE(SUM(i.subtotal), 0) INTO v_consumption
              FROM customer_order o JOIN customer_order_item i ON i.order_id = o.id
             WHERE o.stay_id = v_stay AND o.status <> 'CANCELLED';
            SELECT count(*) INTO v_visits FROM stay s
             WHERE s.customer_id = v_customer AND s.status = 'COMPLETED' AND s.id <> v_stay
               AND s.check_in_at >= date_trunc('month', v_check_in)
               AND s.check_in_at < date_trunc('month', v_check_in) + INTERVAL '1 month';
            v_discount_pct := CASE WHEN v_visits + 1 >= c_min_visits THEN c_discount_pct ELSE 0 END;
            v_discount := round((v_shift_price + v_ot_charge) * v_discount_pct / 100, 2);
            v_deposit  := LEAST(v_deposit, v_shift_price + v_ot_charge - v_discount + v_consumption);
            v_total    := v_shift_price + v_ot_charge - v_discount + v_consumption - v_deposit;

            INSERT INTO charge (receipt_number, stay_id, cash_register_shift_id, user_id, charged_at, shift_price,
                                overtime_minutes, overtime_intervals, overtime_charge, consumption_amount,
                                discount_percentage, discount_amount, applied_deposit, total)
            VALUES ('CHG-' || upper(substr(md5(random()::TEXT || v_stay), 1, 16)), v_stay, v_reg_out.id,
                    v_reg_out.user_id, v_check_out, v_shift_price, v_ot_minutes, v_ot_intervals, v_ot_charge,
                    v_consumption, v_discount_pct, v_discount, v_deposit, v_total)
            RETURNING id INTO v_charge;
            UPDATE customer_order SET charge_id = v_charge WHERE stay_id = v_stay AND status <> 'CANCELLED';

            -- Pagos: ~60 % efectivo, ~28 % tarjeta, ~12 % transferencia; 8 % mixtos (efectivo + tarjeta)
            IF v_total > 0 THEN
                v_r := random();
                IF v_r < 0.08 AND v_total >= 100 THEN
                    v_cash_part := round(v_total / 2, 0);
                    INSERT INTO payment (cash_register_shift_id, payment_method_id, charge_id, amount, user_id, paid_at)
                    VALUES (v_reg_out.id, m_cash, v_charge, v_cash_part, v_reg_out.user_id, v_check_out);
                    INSERT INTO payment (cash_register_shift_id, payment_method_id, charge_id, amount, reference,
                                         user_id, paid_at)
                    VALUES (v_reg_out.id, m_card, v_charge, v_total - v_cash_part,
                            'SIM-' || lpad((random() * 999999)::INT::TEXT, 6, '0'), v_reg_out.user_id, v_check_out);
                ELSE
                    INSERT INTO payment (cash_register_shift_id, payment_method_id, charge_id, amount, reference,
                                         user_id, paid_at)
                    VALUES (v_reg_out.id,
                            CASE WHEN v_r < 0.60 THEN m_cash WHEN v_r < 0.88 THEN m_card ELSE m_transfer END,
                            v_charge, v_total,
                            CASE WHEN v_r >= 0.60 THEN 'SIM-' || lpad((random() * 999999)::INT::TEXT, 6, '0') END,
                            v_reg_out.user_id, v_check_out);
                END IF;
            END IF;

            -- Check-out
            UPDATE stay SET status = 'COMPLETED', check_out_at = v_check_out, check_out_user_id = v_reg_out.user_id
             WHERE id = v_stay;
            INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
            VALUES (h.id, 'OCCUPIED', 'CLEANING', v_reg_out.user_id, v_check_out);

            -- Limpieza (duración según tipo de habitación y camarera)
            v_suffix := CASE WHEN random() < 0.5 THEN 'a' ELSE 'b' END;
            SELECT u.id INTO v_housekeeper FROM user_account u
             WHERE u.username = 'camarera' || h.branch_idx || v_suffix;
            v_clean_minutes := CASE (SELECT name FROM room_type WHERE id = h.room_type_id)
                                   WHEN 'Estándar' THEN 15 WHEN 'Jacuzzi' THEN 22 ELSE 32 END
                               + (random() * 15)::INT
                               + CASE WHEN v_suffix = 'b' THEN 6 ELSE 0 END;
            v_clean_start := v_check_out + (3 + (random() * 12)::INT) * INTERVAL '1 minute';
            v_clean_end   := v_clean_start + v_clean_minutes * INTERVAL '1 minute';
            INSERT INTO cleaning_task (room_id, stay_id, housekeeper_id, assigned_by, created_at, assigned_at,
                                       started_at, completed_at, status)
            VALUES (h.id, v_stay, v_housekeeper, v_reg_out.user_id, v_check_out, v_check_out + INTERVAL '1 minute',
                    v_clean_start, v_clean_end, 'COMPLETED');
            INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
            VALUES (h.id, 'CLEANING', 'AVAILABLE', v_housekeeper, v_clean_end);

            -- Siguiente cliente: más demanda de tarde/noche, menos de madrugada
            v_free_since := v_clean_end;
            t := v_clean_end + (CASE WHEN EXTRACT(HOUR FROM v_clean_end) BETWEEN 2 AND 9
                                     THEN 60 + (random() * 240)::INT
                                     ELSE (random() * 90)::INT END) * INTERVAL '1 minute';
        END LOOP;
    END LOOP;

    -- 3) Cuadre de cajas: esperado = monto inicial + pagos en efectivo - devoluciones en efectivo.
    --    Cada recepcionista tiene distinta probabilidad de descuadre (para reportes). RN-06: con
    --    diferencia, el cierre lleva comentario.
    WITH expected AS (
        SELECT c.id,
               c.opening_amount
               + COALESCE((SELECT SUM(pg.amount) FROM payment pg JOIN payment_method pm ON pm.id = pg.payment_method_id
                            WHERE pg.cash_register_shift_id = c.id AND pm.is_cash AND NOT pg.voided), 0)
               - COALESCE((SELECT SUM(pr.amount) FROM payment_refund pr JOIN payment_method pm ON pm.id = pr.payment_method_id
                            WHERE pr.cash_register_shift_id = c.id AND pm.is_cash), 0) AS amount,
               CASE WHEN random() < 0.08 + (c.user_id % 5) * 0.07
                    THEN (ARRAY[-50, -25, -20, -10, -5, 5, 10, 15])[1 + floor(random() * 8)::INT]
                    ELSE 0 END AS diff
        FROM cash_register_shift c
        WHERE c.id > v_last_register_before)
    UPDATE cash_register_shift c
       SET expected_cash   = e.amount,
           declared_cash   = e.amount + e.diff,
           closing_comment = CASE WHEN e.diff < 0 THEN 'Faltante detectado al contar el efectivo'
                                  WHEN e.diff > 0 THEN 'Sobrante: posible vuelto no entregado' END
      FROM expected e
     WHERE e.id = c.id;

    -- Una reapertura de caja por el gerente (RN-06); la caja quedó cerrada de nuevo después
    INSERT INTO cash_register_reopening (cash_register_shift_id, manager_id, reopened_at, reason, previous_difference)
    SELECT c.id, v_manager, c.closed_at + INTERVAL '2 hours',
           'Revisión de faltante: pago con tarjeta registrado como efectivo', c.difference
      FROM cash_register_shift c
     WHERE c.id > v_last_register_before AND c.difference < 0 ORDER BY c.id LIMIT 1;

    -- 4) Fallas históricas ya resueltas
    INSERT INTO fault_report (room_id, reported_by, reported_at, description, priority, status,
                              resolved_by, resolved_at, resolution_notes)
    SELECT r.id,
           (SELECT id FROM user_account WHERE username = 'camarera' || sb.idx || 'a'),
           (CURRENT_DATE - (2 + (random() * 10)::INT)) + TIME '10:00',
           (ARRAY['Fuga en la regadera', 'Control del aire acondicionado no responde',
                  'Portón del garaje se traba', 'Foco fundido en el baño'])[1 + floor(random() * 4)::INT],
           'MEDIUM', 'RESOLVED', v_admin, (CURRENT_DATE - 1) + TIME '09:00', 'Reparado por mantenimiento'
      FROM room r JOIN seed_branch sb ON sb.branch_id = r.branch_id
     WHERE r.number IN ('103', '109');
END $$;

-- =====================================================================
-- ESTADO "EN VIVO" PARA LA DEMO (sucursal 1, relativo al momento de aplicar la migración)
-- Cada escenario se omite si la habitación no está disponible.
-- =====================================================================
DO $$
DECLARE
    v_branch   INT := (SELECT branch_id FROM seed_branch WHERE idx = 1);
    v_shift    RECORD;
    v_recep    INT;
    v_register INT;
    v_stay     INT;
    v_order    INT;
    v_item     INT;
    v_res      INT;
    v_surcharge NUMERIC;
    v_customers INT[] := ARRAY(SELECT id FROM customer
                               WHERE license_plate ~ '^P[0-9]{3}[A-Z]{3}$' OR anonymous_code LIKE 'ANON-%'
                               ORDER BY id DESC LIMIT 5);
    v_room     RECORD;
    v_now      TIMESTAMPTZ := date_trunc('minute', now());
    v_admin    INT := (SELECT id FROM user_account WHERE username = 'admin');
BEGIN
    -- Caja abierta del turno actual
    SELECT * INTO v_shift FROM staff_shift
     WHERE (start_time < end_time AND LOCALTIME >= start_time AND LOCALTIME < end_time)
        OR (start_time > end_time AND (LOCALTIME >= start_time OR LOCALTIME < end_time));
    SELECT id INTO v_recep FROM user_account
     WHERE username = 'recep1' || CASE v_shift.name WHEN 'MORNING' THEN 'm' WHEN 'AFTERNOON' THEN 't' ELSE 'n' END;
    PERFORM set_config('app.user_id', v_recep::TEXT, TRUE);

    IF EXISTS (SELECT 1 FROM cash_register_shift WHERE user_id = v_recep AND status = 'OPEN') THEN
        RAISE NOTICE 'Datos en vivo omitidos: % ya tiene una caja abierta', v_recep;
        RETURN;
    END IF;
    INSERT INTO cash_register_shift (branch_id, user_id, staff_shift_id, opened_at, opening_amount)
    VALUES (v_branch, v_recep, v_shift.id, v_now - INTERVAL '1 hour', 500) RETURNING id INTO v_register;

    v_surcharge := COALESCE((SELECT percentage FROM surcharge_day WHERE iso_day = EXTRACT(ISODOW FROM v_now)), 0);

    -- 101: ocupada, 3 h por vencer, con un pedido PENDIENTE sin cobrar (RN-05)
    SELECT r.*, cr.rate_id, cr.overtime_rate_id INTO v_room FROM room r
      JOIN v_current_rate cr ON cr.room_type_id = r.room_type_id AND cr.stay_shift_code = '3H'
     WHERE r.branch_id = v_branch AND r.number = '101' AND r.status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'OCCUPIED', status_since = v_now - INTERVAL '2 hours 50 minutes' WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'OCCUPIED', v_recep, v_now - INTERVAL '2 hours 50 minutes');
        INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at, scheduled_end_at,
                          rate_id, overtime_rate_id, surcharge_percentage)
        VALUES (v_room.id, v_customers[1], (SELECT id FROM stay_shift WHERE code = '3H'), v_recep,
                v_now - INTERVAL '2 hours 50 minutes', v_now + INTERVAL '10 minutes',
                v_room.rate_id, v_room.overtime_rate_id, v_surcharge)
        RETURNING id INTO v_stay;
        INSERT INTO customer_order (stay_id, registered_by, origin, status, ordered_at)
        VALUES (v_stay, v_recep, 'ROOM', 'PENDING', v_now - INTERVAL '15 minutes') RETURNING id INTO v_order;
        INSERT INTO customer_order_item (order_id, product_id, quantity, unit_price)
        SELECT v_order, id, 2, price FROM product WHERE name = 'Cerveza nacional' RETURNING id INTO v_item;
        INSERT INTO inventory_movement (branch_id, product_id, type, quantity, order_item_id, user_id, moved_at, note)
        SELECT v_branch, id, 'EXIT', -2, v_item, v_recep, v_now - INTERVAL '15 minutes', 'Pedido #' || v_order
          FROM product WHERE name = 'Cerveza nacional';
        UPDATE inventory SET stock = stock - 2
         WHERE branch_id = v_branch AND product_id = (SELECT id FROM product WHERE name = 'Cerveza nacional');
    END IF;

    -- 102: ocupada, 3 h que entró hace 3 h 40 min (tiempo extra, RN-02)
    SELECT r.*, cr.rate_id, cr.overtime_rate_id INTO v_room FROM room r
      JOIN v_current_rate cr ON cr.room_type_id = r.room_type_id AND cr.stay_shift_code = '3H'
     WHERE r.branch_id = v_branch AND r.number = '102' AND r.status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'OCCUPIED', status_since = v_now - INTERVAL '3 hours 40 minutes' WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'OCCUPIED', v_recep, v_now - INTERVAL '3 hours 40 minutes');
        INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at, scheduled_end_at,
                          rate_id, overtime_rate_id, surcharge_percentage)
        VALUES (v_room.id, v_customers[2], (SELECT id FROM stay_shift WHERE code = '3H'), v_recep,
                v_now - INTERVAL '3 hours 40 minutes', v_now - INTERVAL '40 minutes',
                v_room.rate_id, v_room.overtime_rate_id, v_surcharge);
    END IF;

    -- 107: ocupada, jacuzzi 6 h en tiempo, con un pedido EN PREPARACIÓN (pantalla de cocina)
    SELECT r.*, cr.rate_id, cr.overtime_rate_id INTO v_room FROM room r
      JOIN v_current_rate cr ON cr.room_type_id = r.room_type_id AND cr.stay_shift_code = '6H'
     WHERE r.branch_id = v_branch AND r.number = '107' AND r.status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'OCCUPIED', status_since = v_now - INTERVAL '1 hour' WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'OCCUPIED', v_recep, v_now - INTERVAL '1 hour');
        INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at, scheduled_end_at,
                          rate_id, overtime_rate_id, surcharge_percentage)
        VALUES (v_room.id, v_customers[3], (SELECT id FROM stay_shift WHERE code = '6H'), v_recep,
                v_now - INTERVAL '1 hour', v_now + INTERVAL '5 hours',
                v_room.rate_id, v_room.overtime_rate_id, v_surcharge)
        RETURNING id INTO v_stay;
        INSERT INTO customer_order (stay_id, registered_by, origin, status, ordered_at)
        VALUES (v_stay, v_recep, 'RECEPTION', 'PREPARING', v_now - INTERVAL '10 minutes') RETURNING id INTO v_order;
        INSERT INTO customer_order_item (order_id, product_id, quantity, unit_price)
        SELECT v_order, id, 1, price FROM product WHERE name = 'Hamburguesa con papas' RETURNING id INTO v_item;
        INSERT INTO inventory_movement (branch_id, product_id, type, quantity, order_item_id, user_id, moved_at, note)
        SELECT v_branch, id, 'EXIT', -1, v_item, v_recep, v_now - INTERVAL '10 minutes', 'Pedido #' || v_order
          FROM product WHERE name = 'Hamburguesa con papas';
        UPDATE inventory SET stock = stock - 1
         WHERE branch_id = v_branch AND product_id = (SELECT id FROM product WHERE name = 'Hamburguesa con papas');
    END IF;

    -- 103: en limpieza con tarea asignada a camarera1a (check-in rechazado, RN-03)
    SELECT * INTO v_room FROM room WHERE branch_id = v_branch AND number = '103' AND status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'OCCUPIED' WHERE id = v_room.id;
        UPDATE room SET status = 'CLEANING', status_since = v_now - INTERVAL '5 minutes' WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'OCCUPIED', v_recep, v_now - INTERVAL '2 hours'),
               (v_room.id, 'OCCUPIED', 'CLEANING', v_recep, v_now - INTERVAL '5 minutes');
        INSERT INTO cleaning_task (room_id, housekeeper_id, assigned_by, created_at, assigned_at, status)
        VALUES (v_room.id, (SELECT id FROM user_account WHERE username = 'camarera1a'), v_recep,
                v_now - INTERVAL '5 minutes', v_now - INTERVAL '4 minutes', 'ASSIGNED');
    END IF;

    -- 104: en mantenimiento por una falla abierta de prioridad alta
    SELECT * INTO v_room FROM room WHERE branch_id = v_branch AND number = '104' AND status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'MAINTENANCE', status_since = v_now - INTERVAL '30 minutes',
                        maintenance_note = 'La ducha no tiene agua caliente'
         WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'MAINTENANCE', v_recep, v_now - INTERVAL '30 minutes');
        INSERT INTO fault_report (room_id, reported_by, reported_at, description, priority)
        VALUES (v_room.id, (SELECT id FROM user_account WHERE username = 'camarera1b'),
                v_now - INTERVAL '30 minutes', 'La ducha no tiene agua caliente', 'HIGH');
    END IF;

    -- 105: reservada, llegada en 30 min, anticipo pagado en efectivo en la caja abierta (RN-04)
    SELECT r.*, cr.amount INTO v_room FROM room r
      JOIN v_current_rate cr ON cr.room_type_id = r.room_type_id AND cr.stay_shift_code = '3H'
     WHERE r.branch_id = v_branch AND r.number = '105' AND r.status = 'AVAILABLE';
    IF FOUND THEN
        UPDATE room SET status = 'RESERVED', status_since = v_now - INTERVAL '10 minutes' WHERE id = v_room.id;
        INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
        VALUES (v_room.id, 'AVAILABLE', 'RESERVED', v_recep, v_now - INTERVAL '10 minutes');
        INSERT INTO reservation (room_id, customer_id, stay_shift_id, user_id, created_at, expected_arrival_at,
                                 estimated_amount, deposit_percentage, deposit_amount)
        VALUES (v_room.id, v_customers[4], (SELECT id FROM stay_shift WHERE code = '3H'), v_recep,
                v_now - INTERVAL '10 minutes', v_now + INTERVAL '30 minutes',
                round(v_room.amount * (1 + v_surcharge / 100), 2),
                fn_numeric_configuration('reservation_deposit_percentage'),
                round(v_room.amount * (1 + v_surcharge / 100)
                      * fn_numeric_configuration('reservation_deposit_percentage') / 100, 2))
        RETURNING id INTO v_res;
        INSERT INTO payment (cash_register_shift_id, payment_method_id, reservation_id, amount, user_id, paid_at)
        SELECT v_register, (SELECT id FROM payment_method WHERE code = 'CASH'), v_res, deposit_amount, v_recep,
               v_now - INTERVAL '10 minutes'
          FROM reservation WHERE id = v_res;
    END IF;

    -- Inventario: "Chocolate" de la sucursal 1 justo sobre el mínimo (un pedido más dispara la alerta)
    INSERT INTO inventory_movement (branch_id, product_id, type, quantity, user_id, moved_at, note)
    SELECT v_branch, i.product_id, 'ADJUSTMENT', 21 - i.stock, v_admin, v_now,
           'Ajuste por conteo físico (dato de prueba)'
      FROM inventory i JOIN product p ON p.id = i.product_id
     WHERE i.branch_id = v_branch AND p.name = 'Chocolate' AND i.stock <> 21;
    UPDATE inventory SET stock = 21
     WHERE branch_id = v_branch AND product_id = (SELECT id FROM product WHERE name = 'Chocolate');

    -- "Kit de higiene" de la sucursal 2 bajo el mínimo: el trigger genera una alerta de stock abierta
    INSERT INTO inventory_movement (branch_id, product_id, type, quantity, user_id, moved_at, note)
    SELECT i.branch_id, i.product_id, 'ADJUSTMENT', 12 - i.stock, v_admin, v_now,
           'Ajuste por conteo físico (dato de prueba)'
      FROM inventory i JOIN product p ON p.id = i.product_id
     WHERE i.branch_id = (SELECT branch_id FROM seed_branch WHERE idx = 2) AND p.name = 'Kit de higiene'
       AND i.stock <> 12;
    UPDATE inventory SET stock = 12
     WHERE branch_id = (SELECT branch_id FROM seed_branch WHERE idx = 2)
       AND product_id = (SELECT id FROM product WHERE name = 'Kit de higiene');
END $$;
