#!/usr/bin/env bash
# Sondeo de seguridad de caja negra (EA-05) contra un backend DESECHABLE.
#
# NO apuntar a un entorno con datos reales: crea un usuario, intenta payloads de inyeccion y, al final,
# provoca el bloqueo de la cuenta admin (hallazgo H-06). Levantar un stack aparte, por ejemplo:
#   docker compose -p autostay-qa --env-file /ruta/fuera/del/repo/qa.env up -d --build
#
# Uso:
#   QA_ADMIN_PASSWORD=... qa/security/probe.sh | tee docs/qa/evidence/probe-$(date +%F).txt
# Variables: BASE_URL (def. http://localhost:18080), QA_ADMIN_USER (def. admin), QA_ADMIN_PASSWORD (obligatoria).
set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:18080}"
ADMIN_USER="${QA_ADMIN_USER:-admin}"
: "${QA_ADMIN_PASSWORD:?Definir QA_ADMIN_PASSWORD (la contrasena demo esta en el README)}"
HK_USER="QaCamareraProbe"
HK_PASSWORD="$(python3 -I -c 'import secrets;print(secrets.token_urlsafe(18))')"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

section() { printf '\n== %s\n' "$*"; }
# req METHOD PATH [TOKEN] [JSON_BODY]  -> imprime "METHOD PATH -> HTTP <codigo>  <cuerpo recortado>"
req() {
  local method="$1" path="$2" token="${3:-}" body="${4:-}"
  local args=(-s -o "$TMP/body" -w '%{http_code}' --max-time 15 -X "$method")
  [[ "$method" == HEAD ]] && args=(-s -o "$TMP/body" -w '%{http_code}' --max-time 15 -I)
  [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n "$body" ]] && args+=(-H 'Content-Type: application/json' --data "$body")
  local code; code="$(curl "${args[@]}" "$BASE_URL$path")"
  LAST_CODE="$code"
  local preview
  if [[ "$method" == HEAD ]]; then preview="$(head -n1 "$TMP/body" | tr -d '\r')"
  else preview="$(head -c 110 "$TMP/body" | tr '\r\n' '  ' | sed -E 's/("token":")[^"]+/\1***REDACTED***/')"; fi
  printf '%-6s %-62s -> HTTP %s  %s\n' "$method" "$path" "$code" "$preview"
}
token_of() { python3 -I -c 'import json,sys;print(json.load(open(sys.argv[1])).get("token",""))' "$TMP/body"; }

printf 'Sondeo EA-05  %s  objetivo=%s\n' "$(date -Iseconds)" "$BASE_URL"

section "H-02  Swagger/OpenAPI sin autenticacion (en produccion deberia ser 401/404)"
req GET /swagger-ui/index.html
req GET /v3/api-docs

section "H-08  Cabeceras de seguridad (respuesta 401 de una ruta protegida)"
curl -s -D - -o /dev/null "$BASE_URL/api/auth/me" | grep -iE '^(HTTP|x-content-type|x-frame|cache-control|strict-transport|content-security|referrer-policy|permissions-policy|www-authenticate)' | tr -d '\r'
echo "(ausentes arriba = no enviadas: Content-Security-Policy, Referrer-Policy, Permissions-Policy, Strict-Transport-Security)"

section "CORS: origen permitido vs origen no confiable"
for origin in http://localhost:5173 https://untrusted.example; do
  printf 'Origin %-28s -> ' "$origin"
  curl -s -o /dev/null -D - -X OPTIONS -H "Origin: $origin" -H 'Access-Control-Request-Method: GET' \
    -H 'Access-Control-Request-Headers: Authorization' "$BASE_URL/api/auth/me" \
    | grep -iE '^(HTTP|access-control-allow-origin)' | tr -d '\r' | tr '\n' ' '; echo
done

section "H-01  La cuenta demo sembrada por la migracion V1 funciona en este entorno"
req POST /api/auth/login "" "{\"username\":\"$ADMIN_USER\",\"password\":\"$QA_ADMIN_PASSWORD\"}"
ADMIN_TOKEN="$(token_of)"
[[ -z "$ADMIN_TOKEN" ]] && { echo "Sin token de admin: abortando"; exit 1; }
echo "(token de admin obtenido; no se imprime)"

section "Preparacion: usuario Camarera (sucursal 1) creado por el admin"
req POST /api/admin/users "$ADMIN_TOKEN" "{\"fullName\":\"Fictional Housekeeper\",\"username\":\"$HK_USER\",\"password\":\"$HK_PASSWORD\",\"role\":\"Camarera\",\"branchId\":1}"
req POST /api/auth/login "" "{\"username\":\"$HK_USER\",\"password\":\"$HK_PASSWORD\"}"
HK_TOKEN="$(token_of)"

section "Criterio 2  Camarera contra rutas protegidas (esperado 403; las rutas de ingresos aun no existen: ver nota H-11 sobre 401)"
for p in /api/rooms /api/branches /api/room-types /api/admin/users /api/admin/rooms /api/income /api/ingresos /api/reports/income; do req GET "$p" "$HK_TOKEN"; done
for p in /api/rooms /api/branches /api/room-types; do req HEAD "$p" "$HK_TOKEN"; done
req POST /api/admin/users "$HK_TOKEN" '{}'
req GET /api/rooms "" 

section "Preparacion: usuario Recepcionista (sucursal 1)"
RC_USER="QaRecepcionistaProbe"; RC_PASSWORD="$(python3 -I -c 'import secrets;print(secrets.token_urlsafe(18))')"
req POST /api/admin/users "$ADMIN_TOKEN" "{\"fullName\":\"Fictional Receptionist\",\"username\":\"$RC_USER\",\"password\":\"$RC_PASSWORD\",\"role\":\"Recepcionista\",\"branchId\":1}"
req POST /api/auth/login "" "{\"username\":\"$RC_USER\",\"password\":\"$RC_PASSWORD\"}"
RC_TOKEN="$(token_of)"

section "Criterio 2  Rutas de precios y sucursales (anadidas despues de la 1a revision)"
QUOTE='{"roomTypeId":1,"stayShiftId":1,"checkIn":"2026-12-10T09:00:00","checkOut":"2026-12-10T12:40:00"}'
echo "# POST /api/pricing/quote solo tiene la regla por defecto authenticated(); el rol se valida en el caso de uso"
req POST /api/pricing/quote "$HK_TOKEN" "$QUOTE"
req POST /api/pricing/quote "$RC_TOKEN" "$QUOTE"
req POST /api/pricing/quote "" "$QUOTE"
echo "# tarifas y sucursales de administracion: solo Administrador"
for p in /api/admin/rates /api/admin/rates/catalog /api/admin/rates/room-types/1 /api/admin/branches /api/admin/branches/1; do
  req GET "$p" "$HK_TOKEN"; req GET "$p" "$RC_TOKEN"
done
req PUT /api/admin/rates "$RC_TOKEN" '{}'
req POST /api/admin/branches "$RC_TOKEN" '{}'
req DELETE /api/admin/branches/1 "$RC_TOKEN"
echo "# La recepcionista ve solo su sucursal"
req GET "/api/branches" "$RC_TOKEN"
req GET "/api/rooms?branchId=2" "$RC_TOKEN"

section "Criterio 1  Tarifas y cotizacion: valores invalidos (esperado 400)"
req PUT /api/admin/rates "$ADMIN_TOKEN" '{"rates":[{"roomTypeId":1,"stayShiftId":1,"amount":-1}],"overtime":[{"roomTypeId":1,"hourlyAmount":40}],"surchargeDays":[{"isoDay":1,"percentage":0}]}'
req PUT /api/admin/rates "$ADMIN_TOKEN" '{"rates":[{"roomTypeId":1,"stayShiftId":1,"amount":1e999999999}],"overtime":[{"roomTypeId":1,"hourlyAmount":40}],"surchargeDays":[{"isoDay":1,"percentage":0}]}'
req PUT /api/admin/rates "$ADMIN_TOKEN" '{"rates":[{"roomTypeId":1,"stayShiftId":1,"amount":120}],"overtime":[{"roomTypeId":1,"hourlyAmount":40}],"surchargeDays":[{"isoDay":1,"percentage":100.01}]}'
req GET "/api/admin/rates/catalog?sort=amount;DROP%20TABLE%20rate" "$ADMIN_TOKEN"
req GET "/api/admin/rates/catalog?direction=ASC;SELECT%20pg_sleep(5)" "$ADMIN_TOKEN"
echo "# H-14: fechas extremas en la cotizacion (esperado 4xx; un 500 es hallazgo)"
req POST /api/pricing/quote "$RC_TOKEN" '{"roomTypeId":1,"stayShiftId":1,"checkIn":"+999999999-12-31T23:00:00","checkOut":"+999999999-12-31T23:30:00"}'
req POST /api/pricing/quote "$RC_TOKEN" '{"roomTypeId":1,"stayShiftId":1,"checkIn":"2026-12-10T09:00:00","checkOut":"2036-12-10T09:00:00"}'

section "H-04 / H-13  Un cambio de tarifa por la API: el administrador queda registrado en audit_log? (ver schema-check)"
RATES='{"rates":[{"stayShiftId":1,"amount":121.00},{"stayShiftId":2,"amount":201.00},{"stayShiftId":3,"amount":301.00},{"stayShiftId":4,"amount":351.00}],"hourlyAmount":41.00}'
req PUT /api/admin/rates/room-types/1 "$ADMIN_TOKEN" "$RATES"

section "Criterio 1  Inyeccion SQL en filtros (esperado 400, o 200 con totalElements 0; nunca 500)"
req GET "/api/branches?sort=name;DROP%20TABLE%20branch" "$ADMIN_TOKEN"
req GET "/api/branches?direction=ASC;SELECT%20pg_sleep(5)" "$ADMIN_TOKEN"
req GET "/api/branches?q=%27%20OR%20%271%27%3D%271" "$ADMIN_TOKEN"
req GET "/api/admin/users?q=%27%3B%20DROP%20TABLE%20user_account%3B--" "$ADMIN_TOKEN"
req GET "/api/admin/users?username=admin%27--" "$ADMIN_TOKEN"
req GET "/api/admin/users?sort=password_hash" "$ADMIN_TOKEN"
req GET "/api/admin/rooms?branchId=1&q=%25" "$ADMIN_TOKEN"
req GET "/api/admin/users?size=101" "$ADMIN_TOKEN"
req GET "/api/admin/users?page=-1" "$ADMIN_TOKEN"
section "Errores sin filtrar detalles internos"
req GET /api/admin/users/abc "$ADMIN_TOKEN"
req POST /api/admin/users "$ADMIN_TOKEN" '{"fullName":'
req PATCH /api/branches "$ADMIN_TOKEN"
req GET /api/no-existe "$ADMIN_TOKEN"

section "H-01  Cuentas demo sembradas por V23/V25 con una clave publica (QA_DEMO_PASSWORD, la del repositorio)"
declare -A DEMO_TOKEN
if [[ -n "${QA_DEMO_PASSWORD:-}" ]]; then
  for u in gerente gerente1 gerente2 recep1m recep2t camarera1a cocina1; do
    code="$(curl -s -o "$TMP/body" -w '%{http_code}' --max-time 15 -X POST -H 'Content-Type: application/json' \
      --data "{\"username\":\"$u\",\"password\":\"$QA_DEMO_PASSWORD\"}" "$BASE_URL/api/auth/login")"
    printf 'login %-10s -> HTTP %s\n' "$u" "$code"
    DEMO_TOKEN[$u]="$(token_of)"
  done
else
  echo "(omitido: definir QA_DEMO_PASSWORD para probar las cuentas demo)"
fi

if [[ -n "${DEMO_TOKEN[recep1m]:-}" ]]; then
  R1="${DEMO_TOKEN[recep1m]}"; M1="${DEMO_TOKEN[gerente1]}"; M2="${DEMO_TOKEN[gerente2]}"
  HK="${DEMO_TOKEN[camarera1a]}"; KT="${DEMO_TOKEN[cocina1]}"

  jget() { python3 -I -c 'import json,sys
d=json.load(open(sys.argv[1]))
for k in sys.argv[2].split("."):
    d=d[int(k)] if k.isdigit() else d[k]
print(d)' "$@"; }
  first_available_room() { python3 -I -c 'import json,sys
d=json.load(open(sys.argv[1]))
r=[x for x in d["content"] if x["status"]=="AVAILABLE"]
print(r[int(sys.argv[2])]["id"] if len(r)>int(sys.argv[2]) else "")' "$@"; }
  auth() { curl -s --max-time 20 -H "Authorization: Bearer $1" "${@:2}"; }

  section "Criterio 4/5  Flujo real: check-in con placa PQA1234, visibilidad por rol, check-out, anulacion del pago"
  auth "$R1" -o "$TMP/board" "$BASE_URL/api/rooms?branchId=1&size=100"
  ROOM="$(first_available_room "$TMP/board" 0)"
  REGISTER="$(auth "$R1" "$BASE_URL/api/cash-registers/current" | python3 -I -c 'import json,sys;print(json.load(sys.stdin).get("id",""))' 2>/dev/null || true)"
  echo "habitacion libre: ${ROOM:-ninguna}   caja abierta de recep1m: ${REGISTER:-ninguna}"
  req POST /api/stays/check-in "$R1" "{\"roomId\":$ROOM,\"stayShiftId\":1,\"licensePlate\":\"PQA1234\"}"
  STAY="$(python3 -I -c 'import json,sys;print(json.load(open(sys.argv[1]))["stayId"])' "$TMP/body" 2>/dev/null || true)"
  for who in R1 M1 M2 HK KT; do
    tok="${!who}"
    code="$(curl -s -o "$TMP/board" -w '%{http_code}' --max-time 15 -H "Authorization: Bearer $tok" "$BASE_URL/api/rooms?branchId=1&size=100")"
    plate="$(python3 -I -c 'import json,sys
try:
    d=json.load(open(sys.argv[1])); r=[x["stay"]["plate"] for x in d["content"] if x["id"]==int(sys.argv[2]) and x.get("stay")]
    print(r[0] if r else "-")
except Exception:
    print("(sin cuerpo)")' "$TMP/board" "$ROOM")"
    printf '%-3s tablero de la habitacion %s -> HTTP %s  placa visible: %s\n' "$who" "$ROOM" "$code" "$plate"
  done
  echo "# vista previa del check-out: placa completa solo para la Recepcionista"
  for who in R1 M1 HK KT; do
    tok="${!who}"
    code="$(curl -s -o "$TMP/body" -w '%{http_code}' --max-time 15 -H "Authorization: Bearer $tok" "$BASE_URL/api/stays/$STAY/checkout-preview")"
    printf '%-3s GET /api/stays/%s/checkout-preview -> HTTP %s  %s\n' "$who" "$STAY" "$code" "$(python3 -I -c 'import json,sys
try: print("plate=" + str(json.load(open(sys.argv[1])).get("plate")))
except Exception: print("")' "$TMP/body")"
  done
  req POST "/api/stays/$STAY/check-out" "$R1" '{"paymentMethodCode":"CASH"}'
  auth "$R1" -o "$TMP/charges" "$BASE_URL/api/charges?size=1"
  CHARGE="$(jget "$TMP/charges" content.0.chargeId 2>/dev/null || true)"; PAYMENT="$(jget "$TMP/charges" content.0.payments.0.paymentId 2>/dev/null || true)"
  echo "cargo $CHARGE, pago $PAYMENT"
  echo "# otro rol/sucursal intentando anular ese pago (esperado 403/404, nunca 200)"
  req POST "/api/payments/$PAYMENT/void" "$HK"
  req POST "/api/payments/$PAYMENT/void" "${DEMO_TOKEN[recep2t]}"
  echo "# H-16: la recepcionista anula el pago del check-out sin motivo (el endpoint no recibe cuerpo)"
  req POST "/api/payments/$PAYMENT/void" "$R1"
  auth "$R1" -o "$TMP/charges" "$BASE_URL/api/charges?size=1"
  python3 -I -c 'import json,sys
c=json.load(open(sys.argv[1]))["content"][0]
print("tras anular: cargo", c["status"], "| saldo pendiente", c["balanceDue"], "| pago anulado", c["payments"][0]["voided"])' "$TMP/charges"
  echo "# H-16: intentar cobrar el saldo pendiente (esperado: ya no se puede, la estancia esta COMPLETED)"
  req POST "/api/payments/charges/$CHARGE" "$R1" "{\"amount\":1,\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":$REGISTER}"
  echo "# H-17: segundo intento de anulacion por la recepcionista de otra sucursal sobre el pago ya anulado (409 antes del 403 = oraculo)"
  req POST "/api/payments/$PAYMENT/void" "${DEMO_TOKEN[recep2t]}"
  req POST "/api/payments/999999/void" "${DEMO_TOKEN[recep2t]}"
  echo "# las placas completas tambien salen de /api/reservations (Recepcionista y Gerente)"
  req GET /api/reservations "$R1"
  req GET /api/reservations "$HK"
  req GET /api/reservations "$KT"

  section "Criterio 2  Rol equivocado con cuentas reales (esperado 403)"
  for p in /api/cash-registers /api/charges /api/orders /api/admin/users /api/admin/inventory /api/cleaning-tasks /api/kitchen/orders; do
    req GET "$p" "$HK"
  done
  req GET /api/cleaning-tasks/mine "$R1"
  req GET /api/kitchen/orders "$R1"
  req POST /api/payments/999999/void "$HK"
  req POST /api/payments/999999/void "$KT"

  section "H-17  Caja: el rol se valida despues de buscar el registro (403 si existe, 404 si no)"
  req GET /api/cash-registers/999999 "$HK"
  req GET /api/cash-registers/1 "$HK"
  req POST /api/cash-registers/999999/close "$KT" '{"declaredCash":0}'

  section "Sucursales: gerente de la sucursal 2 (tablero de otra sucursal: 200 por diseno; caja/cobros/reservas: solo los de SU sucursal)"
  req GET "/api/rooms?branchId=1" "$M2"
  req GET /api/cash-registers "$M2"
  req GET /api/charges "$M2"
  req GET /api/reservations "$M2"

  section "H-11 / H-14  Errores con token valido (esperado 404/405/4xx; un 401 indica error de despacho enmascarado)"
  req GET /api/no-such-route "$R1"
  req PATCH /api/branches "$R1" '{}'
  req POST /api/pricing/quote "$R1" '{"roomTypeId":1,"stayShiftId":1,"checkIn":"+999999999-12-31T23:00:00","checkOut":"+999999999-12-31T23:30:00"}'

  section "Criterio 2/3  Credenciales solo por cabecera: ?access_token= y cookie (esperado 401)"
  code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 15 "$BASE_URL/api/rooms/events?access_token=${R1}")"; printf 'GET /api/rooms/events?access_token=...  -> HTTP %s\n' "$code"
  code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 15 -H "Cookie: Authorization=Bearer ${R1}" "$BASE_URL/api/auth/me")"; printf 'GET /api/auth/me con cookie              -> HTTP %s\n' "$code"

  section "H-18  SSE: tope global de conexiones (100) sin limite por usuario"
  codes_file="$TMP/sse.codes"; : > "$codes_file"
  for i in $(seq 100); do
    ( curl -s -o /dev/null -m 30 -w '%{http_code}\n' -H "Authorization: Bearer $R1" -H 'Accept: text/event-stream' \
        "$BASE_URL/api/rooms/events?branchId=1" >> "$codes_file" ) &
  done
  sleep 10
  code="$(curl -s -o /dev/null -m 8 -w '%{http_code}' -H "Authorization: Bearer $M1" -H 'Accept: text/event-stream' "$BASE_URL/api/rooms/events?branchId=1")"
  printf 'otro usuario (gerente1) con 100 flujos abiertos de recep1m -> HTTP %s  (409 = una sola cuenta agota el canal)\n' "$code"
  wait
  echo "flujos de recep1m: $(sort "$codes_file" | uniq -c | tr '\n' ' ')"

  section "H-19  Reserva a anos vista bloquea la habitacion (en el stack desechable)"
  auth "$R1" -o "$TMP/board" "$BASE_URL/api/rooms?branchId=1&size=100"
  ROOM2="$(first_available_room "$TMP/board" 0)"
  if [[ -n "${ROOM2:-}" && -n "${REGISTER:-}" ]]; then
    req POST /api/reservations "$R1" "{\"roomId\":$ROOM2,\"stayShiftId\":1,\"expectedArrivalAt\":\"2100-01-01T10:00:00Z\",\"anonymousCode\":\"QAPROBE0001\",\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":$REGISTER}"
    auth "$R1" -o "$TMP/board" "$BASE_URL/api/rooms?branchId=1&size=100"
    python3 -I -c 'import json,sys
d=json.load(open(sys.argv[1])); room=int(sys.argv[2])
print("estado de la habitacion", room, "tras reservar para 2100-01-01:", next(x["status"] for x in d["content"] if x["id"]==room))' "$TMP/board" "$ROOM2"
  else
    echo "(sin habitacion libre o sin caja abierta)"
  fi
  echo "# H-20: anonymousCode acepta marcado HTML (check-in en otra habitacion libre)"
  auth "$R1" -o "$TMP/board" "$BASE_URL/api/rooms?branchId=1&size=100"
  ROOM3="$(first_available_room "$TMP/board" 0)"
  [[ -n "${ROOM3:-}" ]] && req POST /api/stays/check-in "$R1" "{\"roomId\":$ROOM3,\"stayShiftId\":1,\"anonymousCode\":\"<b>x</b>\"}"
fi

section "H-06  Sin limite por IP: 12 logins fallidos seguidos a un usuario inexistente"
codes=""; for _ in $(seq 12); do
  codes+="$(curl -s -o /dev/null -w '%{http_code} ' --max-time 15 -X POST -H 'Content-Type: application/json' \
    --data '{"username":"NoExiste1","password":"x"}' "$BASE_URL/api/auth/login")"; done
echo "codigos: $codes   (ningun 429 => no hay rate limiting)"

section "H-06  Bloqueo de cuenta como denegacion de servicio: 5 fallos contra 'admin' y luego credencial correcta"
for _ in 1 2 3 4 5; do curl -s -o /dev/null -X POST -H 'Content-Type: application/json' \
  --data "{\"username\":\"$ADMIN_USER\",\"password\":\"incorrecta\"}" "$BASE_URL/api/auth/login"; done
req POST /api/auth/login "" "{\"username\":\"$ADMIN_USER\",\"password\":\"$QA_ADMIN_PASSWORD\"}"
echo "(401 con la contrasena correcta = el admin queda bloqueado 10 min por un tercero sin credenciales)"
