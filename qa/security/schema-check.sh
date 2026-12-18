#!/usr/bin/env bash
# Evidencia de esquema para EA-05 (criterios 2, 4 y 5): solo lecturas (SELECT) sobre information_schema,
# contra la base del stack DESECHABLE autostay-qa.
#
# Uso: QA_ENV_FILE=/ruta/fuera/del/repo/qa.env qa/security/schema-check.sh | tee docs/qa/evidence/schema-$(date +%F).txt
set -euo pipefail
: "${QA_ENV_FILE:?Definir QA_ENV_FILE (el .env temporal del stack autostay-qa)}"
PROJECT="${QA_COMPOSE_PROJECT:-autostay-qa}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

docker compose -f "$REPO_ROOT/compose.yaml" -p "$PROJECT" --env-file "$QA_ENV_FILE" exec -T db \
  sh -c 'psql -X -q -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
\pset border 1
\pset null '(null)'

\echo '== C2  Hash de contrasena: algoritmo y costo (solo el prefijo, nunca el hash completo)'
SELECT left(password_hash, 7) AS prefijo_bcrypt, count(*) AS cuentas FROM user_account GROUP BY 1;

\echo '== C2  Estado de credenciales: tokens guardados como digest (64 hex), nunca en claro'
SELECT count(*) AS tokens, bool_and(token_hash ~ '^[0-9a-f]{64}$') AS todos_son_sha256_hex FROM token_credential;

\echo '== C4  Columnas de placa (texto plano en BD; el enmascarado debe hacerlo el servidor)'
SELECT table_name, column_name, data_type FROM information_schema.columns
WHERE table_schema = 'public' AND column_name ~* '(plate|placa)' ORDER BY 1, 2;

\echo '== C4  Columnas que podrian guardar fotos o documentos de identidad (esperado: ninguna)'
SELECT table_name, column_name, data_type FROM information_schema.columns
WHERE table_schema = 'public'
  AND (column_name ~* '(photo|foto|image|imagen|picture|document|documento|dpi|passport|pasaporte|license_scan|bytea)'
       OR data_type = 'bytea')
ORDER BY 1, 2;

\echo '== C5  Tablas con movimiento de dinero'
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_name IN ('payment','charge','reservation','stay','cash_register_shift','cash_register_reopening','rate','overtime_rate')
ORDER BY 1;

\echo '== C5  Columnas de actor / momento / motivo por tabla monetaria (quien, cuando, por que)'
SELECT table_name, string_agg(column_name, ', ' ORDER BY ordinal_position) AS columnas_de_rastro
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name IN ('payment','charge','reservation','stay','cash_register_shift','cash_register_reopening')
  AND (column_name ~ '(_user_id$|^user_id$|manager_id|closed_by|_by$|_at$|void|reason|status|voided)')
GROUP BY table_name ORDER BY table_name;

\echo '== C5  Anulaciones: columnas que registran actor y momento de la anulacion (esperado: voided_by + voided_at)'
SELECT t.table_name,
       bool_or(c.column_name ~ '^void(ed)?_by$|^voided_user')   AS tiene_actor_de_anulacion,
       bool_or(c.column_name ~ '^void(ed)?_at$')                AS tiene_momento_de_anulacion,
       bool_or(c.column_name ~ 'void.*reason|reason')           AS tiene_motivo
FROM (VALUES ('payment'),('charge'),('stay'),('reservation')) AS t(table_name)
LEFT JOIN information_schema.columns c ON c.table_schema = 'public' AND c.table_name = t.table_name
GROUP BY t.table_name ORDER BY 1;

\echo '== C5  Tablas de auditoria o historial'
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_name ~* '(audit|bitacora|history|log)' ORDER BY 1;

\echo '== C5  Triggers/reglas que vuelvan append-only el rastro (conteo)'
SELECT (SELECT count(*) FROM information_schema.triggers WHERE trigger_schema = 'public') AS triggers,
       (SELECT count(*) FROM pg_rules WHERE schemaname = 'public') AS reglas;

\echo '== C5  Que tablas tienen disparador de auditoria (INSERT/UPDATE) y cuales bloquean DELETE'
SELECT c.relname AS tabla,
       EXISTS (SELECT 1 FROM pg_trigger t WHERE t.tgrelid = c.oid AND NOT t.tgisinternal AND t.tgname LIKE 'trg\_%\_audit') AS audita,
       EXISTS (SELECT 1 FROM pg_trigger t WHERE t.tgrelid = c.oid AND NOT t.tgisinternal AND t.tgname LIKE 'trg\_%\_no\_delete') AS bloquea_delete
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind = 'r'
  AND c.relname IN ('payment_refund','user_account','token_credential','branch','room','room_status_history','rate','overtime_rate','surcharge_day',
                    'system_configuration','payment_method','cash_register_shift','cash_register_reopening','reservation','stay',
                    'charge','payment','customer','customer_order','customer_order_item','product','inventory','inventory_movement',
                    'cleaning_task','fault_report','audit_log')
ORDER BY audita DESC, bloquea_delete DESC, tabla;

\echo '== C5  audit_log: filas por tabla y cuantas NO identifican al usuario (user_id NULL)'
SELECT table_name, operation, count(*) AS filas, count(*) FILTER (WHERE user_id IS NULL) AS sin_usuario
FROM audit_log GROUP BY 1, 2 ORDER BY 1, 2;

\echo '== C5  Quien puede saltarse los disparadores: duenio de las tablas = usuario de la aplicacion'
SELECT current_user AS usuario_de_la_sesion,
       (SELECT tableowner FROM pg_tables WHERE tablename = 'audit_log') AS duenio_de_audit_log,
       (SELECT rolsuper FROM pg_roles WHERE rolname = current_user) AS es_superusuario,
       has_table_privilege(current_user, 'audit_log', 'TRUNCATE') AS puede_truncar_audit_log;

\echo '== H-05  Enmascarado de placa en la BD: funcion y vista (la columna completa sigue en v_room_board)'
SELECT fn_mask_license_plate('ABC123') AS placa_6_caracteres, fn_mask_license_plate('ABCDE') AS placa_5_caracteres,
       fn_mask_license_plate('AB12') AS placa_4_caracteres;
SELECT column_name FROM information_schema.columns WHERE table_name = 'v_room_board' AND column_name ~ 'plate' ORDER BY 1;

\echo '== H-01  Cuentas sembradas por rol (V1, V23, V25): activas y con el mismo hash de clave'
SELECT r.name AS rol, count(u.id) AS cuentas, count(DISTINCT u.password_hash) AS hashes_distintos
FROM role r LEFT JOIN user_account u ON u.role_id = r.id AND u.active GROUP BY r.name ORDER BY 1;

\echo '== C5  payment_refund: columnas de rastro (no hay motivo)'
SELECT column_name FROM information_schema.columns WHERE table_name = 'payment_refund' ORDER BY ordinal_position;

\echo '== H-13  Tarifas: versiones por tipo/turno (si una tarifa se edita el mismo dia, no aparece fila nueva)'
SELECT room_type_id, stay_shift_id, count(*) AS versiones, max(valid_from) AS ultima_vigencia FROM rate
GROUP BY 1, 2 HAVING room_type_id = 1 ORDER BY 2;

\echo '== Datos sembrados: roles y usuarios por rol (demo)'
SELECT r.name AS rol, count(u.id) AS usuarios FROM role r LEFT JOIN user_account u ON u.role_id = r.id GROUP BY r.name ORDER BY 1;
SQL
