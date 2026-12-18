# EA-05 — Revisión de controles de seguridad sobre el sistema integrado

| | |
|---|---|
| Rol | QA y Seguridad |
| Repositorios | `autostay-backend` y `autostay-frontend` (rama `develop` en ambos) |
| Corrida 1 | 2026-12-14, backend `1095643` |
| Corrida 2 | 2026-12-16, backend `2c88c2c` (pricing, sucursales admin, billing, V10–V15 con `audit_log`) |
| Corrida 3 | 2026-12-18, backend `2552ff4`, frontend `3f03243` (**95 endpoints**, V16–V25, estancias, reservas, caja, pagos, pedidos, inventario, limpieza, SSE) |
| Herramientas | Semgrep CE 1.189.0 (Docker) con reglas del registry y **reglas propias**, gitleaks (Docker), JUnit + Testcontainers (Postgres 18.7), `curl` y `psql` contra un stack desechable, `jshell` y `node` como consolas de exploración |
| Estado | **Corrida 3 completa. Pendiente la corrida 4 (repetición) tras las correcciones del equipo.** |

## 1. Alcance y método

En la corrida 3 ya existen los módulos que bloqueaban los criterios 4 y 5: `stays`, `reservations`, `billing` (caja, cobros, pagos, anulaciones, reembolsos), `orders`, `inventory`, `housekeeping`, la vista `v_room_board` y el canal SSE del tablero. Siguen vacíos `reporting` y `audit` (**no hay API de lectura de la bitácora**: la pantalla Bitácora del frontend es simulada). Endpoints: 95 en 27 controladores.

Tres capas, porque Semgrep (análisis estático) no ve configuración dinámica ni reglas de negocio:

1. **Estática**: Semgrep (registry + 13 reglas propias con pruebas) sobre ambos repos y gitleaks sobre el historial completo.
2. **Dinámica**: 1646 casos JUnit propios en 8 clases (`src/test/java/.../security/`, Testcontainers y un servidor HTTP real), más sondeo de caja negra y consultas de esquema sobre un stack aislado `autostay-qa` (puerto 18080, base nueva con los datos demo de V23, destruido al terminar; el stack de desarrollo en `:8080` no se tocó).
3. **Revisión manual** de código y migraciones para lo que ninguna herramienta decide.

## 2. Resultado por criterio de cierre

| # | Criterio | C1 | C2 | **C3** | Resumen |
|---|---|---|---|---|---|
| 1 | Entradas inválidas rechazadas en servidor; consultas parametrizadas | Cumple | Cumple | **Cumple** (con H-14, H-20) | 65 sitios SQL con fragmentos concatenados: todos seguros (constantes, enums o listas blancas, valores con `?`). 24 listados × 20 filtros × 14 payloads hostiles, 34 cuerpos monetarios/de estancia inválidos y 8 placas hostiles: siempre 4xx o resultado vacío, sin 5xx ni fugas. Excepciones: fechas extremas (H-14) y `anonymousCode` sin alfabeto (H-20) |
| 2 | Hash con sal, expiración y acceso por rol; camarera no obtiene ingresos | Parcial | Parcial | **Parcial** | Hash ✔ (`$2a$12$`, sal), expiración ✔, **matriz de 5 roles × 93 endpoints (+ login y logout) ✔** (denegados reciben 403 sin datos; credenciales solo por cabecera). **Sigue sin existir endpoint de ingresos** (`reporting` vacío): la prueba literal está *Bloqueada*; hay guardián. Brechas: H-17 (rol validado después de buscar), H-06, H-18 |
| 3 | Secretos fuera de control de versiones, ambos repos y ejemplos | Cumple c/obs. | Cumple c/obs. | **Cumple con observaciones (peor)** | Sin secretos reales (gitleaks 0 fugas en 52 + 71 commits; `.env` real sin coincidencias). Pero **23 cuentas con clave publicada se crean en todo entorno** (V1, V23, V25) y Swagger queda abierto con el perfil `local` de compose (H-01, H-02) |
| 4 | Placa enmascarada fuera de recepción/gerencia; sin fotos ni documentos | Bloqueado | Bloqueado | **Cumple por HTTP; parcial en BD** | Tablero, SSE y reservas respetan el rol (verificado con flujo real); la vista previa de salida solo la ve la Recepcionista; la placa no llega a la bitácora ni a cargos, cocina o limpieza; sin fotos ni documentos ✔. En BD sigue en texto plano, `fn_mask_license_plate` filtra 4 de 5 caracteres en placas cortas y `v_room_board` expone la columna completa (H-05) |
| 5 | Todo movimiento monetario con rastro, incluidas anulaciones | No cumple | Parcial | **Parcial** | **El actor ya se registra** en estancias, cargos, pagos, cajas, pedidos y reservas (`JdbcAuditUserContext`; 0 filas sin usuario en esas tablas). Falta: tarifas sin actor, anulaciones sin motivo ni columnas propias, **anular el cobro del check-out permite quedarse el efectivo (H-16)**, no hay API de lectura, el rol de la app es superusuario y puede borrar la bitácora (H-04) |

## 3. Semgrep v2: resultados y triage

Comando: `qa/semgrep/scan.sh` (imagen fijada `semgrep/semgrep:1.189.0`, `--metrics=off`; `SARIF=1` agrega el `.sarif`; `SEMGREP_FAIL=1` sale con 1 si hay hallazgos). Rulesets del registry, todos verificados con HTTP 200: `p/java`, `p/findsecbugs`, `p/owasp-top-ten`, `p/security-audit`, `p/sql-injection`, `p/secrets`, `p/dockerfile`, `p/docker-compose`, `p/github-actions` (backend); `p/javascript`, `p/typescript`, `p/owasp-top-ten`, `p/xss`, `p/secrets`, `p/github-actions` (frontend). `p/spring` **no existe** (404). Las reglas propias viven en `qa/semgrep/rules/` y se validan con `semgrep scan --validate` y `semgrep test`.

### Backend — 206 hallazgos (58 ERROR, 148 WARNING), 0 errores de parseo

482 archivos rastreados, 274 reglas. Evidencia: `docs/qa/evidence/semgrep-backend-2026-12-18.{txt,json}` (c2: 44 hallazgos / 10 sitios; c1: 25 / 7).

| Categoría | Hallazgos | Sitios | Veredicto |
|---|---|---|---|
| SQL concatenado (`SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE`, `…GENERATED_FROM_NONCONSTANT_STRING`, `CUSTOM_INJECTION-2`) del registry | 169 | **65**, todos en `*/infrastructure/db`: orders (20), inventory (14), housekeeping (10), billing (7), rooms (5), identity (4), pricing (3), reservations (2) | **Falso positivo en los 65.** Fragmentos constantes (`SELECT … FROM …`) más `WHERE` armado con cláusulas fijas (`" AND x = ?"`); valores siempre enlazados; `ORDER BY` desde `switch` sobre enums (`UserSort`, `RoomSort`, `BranchSort`, `InventoryView`, `CashRegisterSort`…) o listas blancas validadas en el constructor del record; `IN (?,?…)` con marcadores generados. Verificado con 6720 peticiones hostiles (`ListFiltersHostileIntegrationTests`) más los 639 casos de la c2 |
| `HARD_CODE_KEY-2/-4` | 9 | `BillingUseCase:49,50`, `DbBillingRepository:32,33`, `PricingUseCase:44,45`, `RateCatalogQuery:14`, `ReservationConfigurationService:11,12` | **Falso positivo**: nombres de claves de configuración y de columnas, no secretos |
| SQL en pruebas del equipo | 5 | 4 sitios en `BillingUseCaseIntegrationTests`, `DbBillingRepositoryIntegrationTests` | Ruido; sin entrada externa |
| **Reglas propias** | **23** | ver abajo | 7 hallazgos reales |

Reglas propias del backend (cada una con caso `ruleid`/`ok`; 7/7 pasan) y su resultado sobre el código real:

| Regla | Criterio | Hallazgos | Lectura |
|---|---|---|---|
| `autostay.record-sensitive-without-tostring` | 2/3/4 | **16** en 15 records | Reales: `ChangePasswordRequest` (2 contraseñas), `CheckInRequest`, `ReservationCreateRequest` y los comandos/DTO con placa. Su `toString()` por defecto imprimiría la contraseña o la placa (H-23) |
| `autostay.usecase-write-without-audit-actor` | 5 | **7** en 5 métodos | `PricingUseCase.saveRates` y `saveRoomTypeRates` (**rate está auditada y queda con actor NULL**: real, H-04) e `InventoryUseCase.setMinimum/enter/adjust` (inventario no está auditado: cobertura) |
| `autostay.requestbody-without-valid` | 1 | 0 | Todos los `@RequestBody`/`@ModelAttribute` llevan `@Valid` (guardia) |
| `autostay.plate-in-response-dto` | 4 | 0 | Solo `BoardStayResponse`, `ReservationResponse` y `CheckoutPreviewResponse` exponen placa (permitidos y probados) |
| `autostay.money-table-write-outside-repo` | 5 | 0 | Ninguna escritura monetaria fuera de `infrastructure/db` (guardia) |
| `autostay.token-in-query-param` | 2/3 | 0 | Ningún parámetro de consulta lleva credenciales (guardia; confirmado con HTTP) |
| `autostay.new-permitall` | 2/3 | 0 | `permitAll()` solo en login, Swagger (perfil `local`) y despacho ASYNC (guardia) |

No se pudo hacer una regla de *taint* "parámetro de petición → SQL": Semgrep CE no sigue datos entre archivos (controlador → caso de uso → repositorio); por eso el SQL se cubre con pruebas dinámicas y triage manual.

Lo que Semgrep **no** encontró y la revisión manual o las pruebas sí: contraseñas demo (H-01), anulación sin motivo y cobro irrecuperable (H-16), orden de validación del rol (H-17), tope SSE (H-18), horizonte de reservas (H-19), 401 por error (H-11), tarifa en sitio (H-13) y todo lo que es regla de negocio.

### Frontend — 8 hallazgos (todos de reglas propias; el registry da 0)

110 archivos, 145 reglas. **El registry no analiza plantillas `.vue`**; por eso hay 6 reglas propias (6/6 pasan): `web-storage-write`, `vue-html-sink`, `csv-download-without-formula-guard`, `screen-served-by-mocks`, `console-log-sensitive`, `token-getter-exported`.

| Archivo:línea | Regla | Lectura |
|---|---|---|
| `src/stores/auth.js:19` | `web-storage-write` | Token en `sessionStorage` (H-07) |
| `src/utils/csv.js:10` | `csv-download-without-formula-guard` | CSV sin neutralizar `= + - @` (H-21; demostrado con `node`) |
| `src/api/audit.js:7`, `reports.js:6`, `settings.js:7`, `checkout.js:16`, `reservations.js:17` | `screen-served-by-mocks` | `*_CONNECTED = false`: datos simulados aunque `VITE_USE_MOCKS=false`; la **Bitácora** (criterio 5) y los reportes se alimentan de mocks (H-22) |
| `src/api/http.js:20` | `token-getter-exported` | `getToken()` expone el token a cualquier módulo (informativo) |

Sin sinks XSS (`v-html`, `innerHTML`, `eval`…); `console.log` ausente; `console-log-sensitive`: 0. Cambio de contraseña y cobros pasaron a **conectados** en `3f03243` (`PASSWORD_CONNECTED`/`CHARGES_CONNECTED = true`).

### Otras verificaciones estáticas
- **gitleaks** (`--log-opts=--all`): backend 52 commits, frontend 71, sin fugas (`gitleaks-2026-12-18.txt`). El valor real de `POSTGRES_PASSWORD` del `.env` local: 0 coincidencias en historial, archivos rastreados y evidencia.
- `.env` ignorado y sin versionar en ambos repos; `.env.example` solo trae marcadores.
- Reglas propias y workflows validados (`--validate`, `semgrep test`, `actionlint`: 0 avisos); los archivos de QA se escanean con 0 hallazgos.

## 4. Pruebas dinámicas (corrida 3)

`./mvnw test` con JDK 25 sobre `2552ff4` + QA: **1720 pruebas, 0 fallos, 14 errores, 15 omitidas**. Los 14 errores son pruebas del equipo (H-10) y fallan igual ejecutadas solas; las 15 omitidas son brechas conocidas.

| Clase | Casos | Qué comprueba |
|---|---|---|
| `AccessControlIntegrationTests` | 737 | **93 endpoints** (más login y logout, aparte) × sin token → 401; 5 roles × 93 endpoints (denegados: 403 y ningún dato); `HEAD` con rol equivocado en todas las rutas `GET`; recepcionista y gerente confinados a su sucursal; Camarera/Cocina contra 8 rutas de ingresos candidatas; **guardián**: falla si aparece un endpoint sin fila. En la c3 falló con los 63 endpoints nuevos hasta completarse |
| `InputValidationIntegrationTests` | 639 | 4 listados × 11 filtros × 14 payloads hostiles; 16 cuerpos inválidos de alta de usuario; asignación masiva; 405/415/400 sin fugas |
| `PricingAndBranchValidationIntegrationTests` | 172 | `PUT /api/admin/rates` con 20 cuerpos inválidos, `room-types/{id}`, catálogo con 8 × 14 payloads, sucursales, cotizaciones inválidas |
| `ListFiltersHostileIntegrationTests` | 24 (6720 peticiones) | 24 listados nuevos (inventario, productos, cajas, cobros, reservas, pedidos, cocina, limpieza, fallas…) × 20 filtros × 14 payloads: solo 2xx/4xx, sin 401, sin fugas, sin latencia de `pg_sleep`, filas intactas |
| `MoneyAndStayBodyValidationIntegrationTests` | 44 (1 omitida) | 34 cuerpos monetarios/de estancia inválidos (importe 0, negativo, 3 decimales, 9 dígitos, `1e999999999`, método y caja inválidos, pedidos, reservas) → 400 sin crear filas; 8 placas hostiles rechazadas; el caso de uso acota pedidos de 1001 líneas o cantidad 2147483647 |
| `StayPaymentFlowSecurityIntegrationTests` | 13 (3 omitidas) | **Flujo real**: check-in con placa → tablero enmascarado para A/M/R y 403 para H/K; búsqueda `q` no encuentra placas; reservas con placa completa solo a R/M; vista previa de salida solo R; la placa no llega a `audit_log` ni a cargos/cajas; check-out → `audit_log.user_id` = recepcionista en `stay`, `charge`, `payment`; anulación atribuida; otra sucursal no alcanza caja, cargo, estancia ni reserva |
| `ErrorHandlingOverHttpSecurityIntegrationTests` | 7 (4 omitidas) | **Servidor HTTP real**: token en query (`access_token`, `token`, `authorization`) y en cookie → 401 (`/api/rooms/events` incluido); header válido → 200. Brechas del despacho de errores (H-11) |
| `AuditTrailIntegrationTests` | 10 (5 omitidas) | Lo que garantiza la BD: cargos, pagos y anulaciones en `audit_log` con valores viejo/nuevo; el disparador registra al actor si la transacción lo fija; `DELETE` bloqueado (`RN081`) y bitácora inmutable (`RN082`); 11 tablas auditadas |

**Modo brechas** (`./mvnw test -Dqa.knownGaps=true -Dtest='com.sevennstack.autostay.security.*Tests'`): **15 pruebas de brecha, 23 casos en rojo**, que son exactamente los hallazgos abiertos. Deben pasar a verde al corregirlos:

| Prueba de brecha | Hallazgo | Qué demuestra |
|---|---|---|
| `gap_chargeCreatedThroughTheUseCaseRecordsTheActorInTheAuditLog`, `gap_rateChangesThroughTheApiRecordTheAdministrator` | H-04 | `BillingUseCase.createCharge` directo y los cambios de tarifa dejan `audit_log.user_id = NULL` (el flujo de check-out sí fija el actor) |
| `gap_voidsRecordActorTimestampAndReasonInTheirOwnRow`, `gap_theApplicationRoleCannotBypassTheTriggers` | H-04 | sin `voided_by`/`voided_at`/motivo en `payment`; el rol de la app puede `TRUNCATE audit_log` |
| `gap_voidingAPaymentRequiresAReason` | H-16 | anular un pago vivo sin motivo da 200 |
| `gap_roleIsCheckedBeforeTheRecordIsLookedUp` (9 casos) | H-17 | Administrador, Camarera y Cocina reciben 404 (id inexistente) en lugar de 403 en `GET /api/cash-registers/{id}`, `/summary` y `POST …/close` |
| `gap_voidingAnotherBranchsPaymentAnswersTheSameWhateverItsState` | H-17 | pago ya anulado → 409 antes del 403 |
| `gap_reservationsCannotBeCreatedYearsAhead`, `gap_extremeDatesAreRejectedCleanlyByReservationsAndCharges` | H-19 | reserva para 2100 → habitación `RESERVED`; cotización de reserva con año +999999999 → 200 |
| `gap_anonymousCodeIsRestrictedToASafeAlphabet` | H-20 | `anonymousCode` `<b>x</b>` se acepta (201) |
| `gap_unknownRouteWithAValidTokenIs404Not401`, `gap_wrongMethodWithAValidTokenIs405Not401`, `gap_anUnhandledExceptionIsNeverReportedAsAnExpiredSession` | H-11 | con token válido: ruta inexistente, método erróneo y excepción sin manejar responden **401** |
| `gap_extremeQuoteDatesAreRejectedCleanly` | H-14 | año +999999999 → `DateTimeException` sin manejar |
| `gap_sameDayRateEditsDoNotRewriteTheRateOfAnExistingStay` | H-13 | 2.ª edición del día: una estancia creada con 102,00 se leería con 103,00 |

**Sondeo de caja negra** (`qa/security/probe.sh` → `probe-2026-12-18.txt`) sobre un stack con los datos demo de V23: login de 7 cuentas demo con la clave del repositorio (200); flujo check-in con placa → tablero (`P***234`), vista previa (`PQA1234` solo R; 403 a M/H/K), check-out, **anulación del pago por la propia recepcionista (200, sin motivo) → cargo `ISSUED`, saldo 145,20 pendiente, reintento de cobro 409 `charge_not_payable`**; otro rol o sucursal anulando el pago: 403; segundo intento de otra sucursal sobre el pago anulado: **409** (oráculo); ruta inexistente, `PATCH /api/branches` y cotización de año extremo con token válido: **401**; `?access_token=` y cookie: 401; **100 flujos SSE de una sola cuenta → el gerente recibe 409** (H-18); reserva para 2100-01-01: 201 y habitación `RESERVED`; check-in con `anonymousCode` `<b>x</b>`: 201. **Esquema** (`qa/security/schema-check.sh` → `schema-2026-12-18.txt`): 11 tablas auditadas; `audit_log` con 0 filas sin usuario en caja, cargos, pagos, estancias, pedidos y reservas y **5 sin usuario en `rate`/`overtime_rate`**; rol de la app superusuario y dueño (`puede_truncar_audit_log = t`); `fn_mask_license_plate('ABCDE')` = `A*CDE`; 25 cuentas activas (23 sembradas + 2 creadas por el sondeo); `payment_refund` sin columna de motivo.

**Consolas**: `node` sobre la lógica de `csv.js` (`node-csv-2026-12-18.txt`): `=HYPERLINK(...)`, `+cmd…`, `@SUM` salen sin neutralizar. Corridas 1–2: `jshell` (sal de BCrypt, `UserSort`/`RoomSort` rechazan SQL) y `node` (filtro `redirect`).

## 5. Hallazgos

Severidad: **Alta** = criterio de cierre incumplido o explotable con impacto directo; **Media** = debilidad real con mitigaciones parciales; **Baja** = endurecimiento o higiene.
Estado: *Abierto* · *Parcial* (mejoró, no cerrado) · *Mitigado* · *Cerrado* · *Bloqueado*.

| ID | Sev. | Crit. | Hallazgo | Evidencia | Recomendación | Estado (c3) |
|---|---|---|---|---|---|---|
| H-16 | **Alta** | 5 | **Anular el cobro del check-out permite quedarse el efectivo.** `POST /api/payments/{id}/void` no recibe motivo, no pide segunda aprobación y no revisa la estancia ni el cargo: la propia recepcionista, mientras su caja está abierta, anula el pago; el cargo queda `ISSUED`, la estancia `COMPLETED`, el saldo **no se puede volver a cobrar** (`charge_not_payable`) y el efectivo esperado de la caja baja en ese importe, así que **la caja cuadra** sin que nadie lo note. Solo queda la fila de `audit_log` | `StayPaymentFlowSecurityIntegrationTests` (órdenes 11–12); `gap_voidingAPaymentRequiresAReason`; `probe-2026-12-18.txt` (§Flujo real); `PaymentUseCase.java:323-380` | Exigir motivo (columna `void_reason`) y aprobación de Gerencia para anular cobros de check-out; si se anula, reabrir el cargo/estancia o generar nota de crédito; alertar anulaciones por caja y turno | **Abierto (nuevo)** |
| H-04 | **Alta** | 5 | **Rastro parcial.** Corregido: el actor se fija en cobros, cajas, estancias, reservas y pedidos (`JdbcAuditUserContext`). Sigue: (a) `PricingUseCase.saveRates/saveRoomTypeRates` y `BillingUseCase.createCharge` directo no fijan actor (`user_id` NULL); nada obliga a que no sea NULL; (b) anulaciones sin `voided_by`/`voided_at`/motivo (solo la fila de bitácora); reembolsos sin motivo; (c) el usuario de la app es **superusuario y dueño**: `TRUNCATE`/`DISABLE TRIGGER` borran todo; (d) sin auditar: `user_account`, `branch`, `room`, `surcharge_day`, `system_configuration`, `product`, `payment_method`, inventario; `rate`/`overtime_rate` borrables; (e) **no hay API de lectura de `audit_log`** (módulo `audit` vacío) | 4 `AuditTrailIntegrationTests` en modo brechas; `schema-2026-12-18.txt` (§C5); regla `usecase-write-without-audit-actor`; `V15__audit_log.sql`; `docs/pending-backend-review.md:44` | `CHECK`/trigger que rechace `app.user_id` NULL en tablas monetarias; columnas de anulación y motivo obligatorio; rol de aplicación **no dueño y no superusuario** (`REVOKE TRUNCATE`); extender disparadores; API de bitácora para Gerencia que **excluya** valores sensibles | **Parcial** (c2: abierto) |
| H-01 | **Alta** si se despliega | 3 | **Peor.** `admin`/`admin1234` (V1) más **22 cuentas** de V23/V25 (`gerente`, `gerente1-3`, `recep{1-3}{m,t,n}`, `camarera{1-3}{a,b}`, `cocina1-3`) con la clave publicada `AutoStay2026`, activas en **todo entorno** (Flyway sin perfil), más 500 placas ficticias y 14 días de historial. Verificado: las 7 cuentas probadas inician sesión en un stack limpio | `V1…:37-38`, `V23:12-13,56-76`, `V25:3-9`; `probe-2026-12-18.txt` (§H-01); `schema-2026-12-18.txt` (§H-01: 25 cuentas activas, 23 sembradas) | Sembrar datos demo solo con un perfil `demo`/`local` (`spring.flyway.locations` por perfil o `afterMigrate` condicionado); primer admin con clave por variable de entorno y cambio obligatorio; retirar la clave del `@Schema` y de los docs públicos | Abierto (empeora) |
| H-02 | **Media** | 3 | `compose.yaml:7` fija el perfil `local`: Swagger UI y `/v3/api-docs` sin autenticación (ahí se publica la contraseña demo) | `compose.yaml:7`; `SecurityConfiguration.java`; `probe-2026-12-18.txt` | Perfil `local` solo para desarrollo; otro en despliegue, o proteger/deshabilitar la documentación | Abierto |
| H-11 | **Media** | — | Cualquier error que Spring reenvía a `/error` se responde **401** aunque el token sea válido: ruta inexistente, método no permitido y **excepciones sin manejar** (no hay `@ExceptionHandler(Exception)` ni se permite el despacho ERROR; solo se agregó ASYNC). El frontend cierra la sesión ante todo 401 (salvo login) y el 500 real queda oculto. **Reproducido con HTTP real** (MockMvc no lo ve) | `ErrorHandlingOverHttpSecurityIntegrationTests` (3 brechas); `probe-2026-12-18.txt` (§H-11) | `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` + `@ExceptionHandler(Exception.class)` → `{"code":"internal_error"}` 500; el frontend debería distinguir 401 de sesión vencida | Abierto |
| H-13 | **Media** | 5 | Editar tarifas el mismo día **reescribe el historial**: `DbPricingRepository.saveRate` hace `UPDATE rate SET amount` si la vigencia actual empieza hoy y el check-out cobra desde `stay.rate_id` (`DbBillingRepository:163-168`): una estancia ya abierta se cobra con el precio nuevo. Pasa en la **primera** edición tras desplegar (las tarifas de V10 tienen `valid_from` = día de la migración) | `gap_sameDay…`; `schema-2026-12-18.txt` (§H-13) | Insertar siempre una versión nueva o copiar el precio en `stay`/`charge` | Abierto |
| H-18 | **Media** | 2 | **SSE: una sola cuenta agota el canal.** Tope global de 100 conexiones sin límite por usuario ni sucursal: con 100 flujos de `recep1m`, `gerente1` recibe 409 `board_connection_limit`; cada flujo vive hasta 5 min y retiene el token en memoria | `probe-2026-12-18.txt` (§H-18); `RoomBoardStream` | Límite por usuario (p. ej. 3) y por sucursal; cerrar flujos del mismo usuario más antiguos | Abierto (nuevo) |
| H-06 | **Media** | 2 | Sin límite de intentos por IP; el bloqueo por cuenta (5 fallos/10 min) permite que un tercero deje fuera a cualquiera (probado con `admin`); sin vida máxima del token ni purga de `token_credential` | `probe-2026-12-18.txt` (§H-06) | Límite por IP + usuario con retroceso exponencial; vida absoluta del token; purga | Abierto |
| H-07 | **Media** | 2/3 | El frontend guarda el token en `sessionStorage` (`docs/identity-security.md:68` pide memoria); además `getToken()` lo expone. Sin sinks XSS | regla `web-storage-write` en `src/stores/auth.js:19`; `token-getter-exported` | Token solo en memoria, o cookie `HttpOnly` + CSRF, o CSP estricta | Abierto |
| H-05 | **Baja** (antes Media) | 4 | Por HTTP se cumple (ver §2, criterio 4). Queda: `customer.license_plate` en texto plano; `fn_mask_license_plate`/`ReservationResponse.visiblePlate` dejan ver 4 de 5 caracteres en placas de 5 (`A*CDE`); `v_room_board.license_plate` expone la columna completa a cualquier rol de BD; el tablero enmascara **también** a Recepción y Gerencia (más estricto que RN-07; confirmar si es intencional) | `StayPaymentFlowSecurityIntegrationTests` (órdenes 1–5); `schema-2026-12-18.txt` (§H-05) | Máscara que oculte más en placas cortas; revocar la columna completa de la vista; cifrar o hashear en reposo si se exige | **Parcial** (c2: bloqueado) |
| H-17 | **Baja** | 2 | **El rol se valida después de buscar el registro.** `GET /api/cash-registers/{id}`, `/summary` y `POST …/close` responden 404 (inexistente) o 403 (existente) a Administrador, Camarera y Cocina: oráculo de existencia; `close` además toma `FOR UPDATE` antes de autorizar. Igual en pagos (409 `payment_already_voided` antes del 403, probado); según revisión de código también en pedidos, estancias y tareas; `customer_identifier_conflict` revela que una placa existe | `gap_roleIsCheckedBeforeTheRecordIsLookedUp` (9 casos); `gap_voidingAnotherBranchs…`; `probe-2026-12-18.txt` (§H-17) | Validar rol y sucursal antes de consultar o bloquear; responder igual a "no existe" y "otra sucursal" | Abierto (nuevo) |
| H-19 | **Baja** | 1/5 | **Reservas sin horizonte**: una reserva para 2100 deja la habitación `RESERVED` hasta que el job de no-show la libere; una recepcionista puede bloquear todas las habitaciones; la cotización de reserva acepta el año +999999999 | `gap_reservationsCannotBeCreatedYearsAhead`; `probe-2026-12-18.txt` (§H-19) | Máximo de anticipación (p. ej. 90 días) y tope de reservas activas por cliente/caja | Abierto (nuevo) |
| H-14 | **Baja** | 1 | La cotización de estancias acepta años extremos: `DateTimeException` sin manejar (500 → 401 por H-11); cobros e inventario aceptan rangos `from/to` sin tope | `gap_extremeQuoteDates…`; `probe-2026-12-18.txt` | Validar rango de fechas y duración máxima; manejador genérico (H-11) | Abierto |
| H-20 | **Baja** | 1 | `anonymousCode` solo tiene `@Size(12)`: acepta marcado HTML y cualquier carácter, sin normalizar (duplica clientes y el descuento mensual depende del cliente); vector de XSS almacenado si se renderiza sin escapar (el frontend hoy escapa) | `gap_anonymousCodeIsRestrictedToASafeAlphabet`; `probe-2026-12-18.txt` (§H-20) | `@Pattern("[A-Za-z0-9-]{4,12}")` y normalizar a mayúsculas | Abierto (nuevo) |
| H-22 | **Media** | 5 | **Pantallas simuladas**: Bitácora (`AUDIT_CONNECTED=false`), Reportes y Ajustes sirven datos de `mocks/` aunque `VITE_USE_MOCKS=false`; la Gerencia puede creer que ve una bitácora real que el backend aún no publica. (Cambio de contraseña y cobros ya están conectados) | regla `screen-served-by-mocks` (5 sitios) | Mostrar un aviso visible "simulado", o ocultar la pantalla hasta conectar el endpoint | Abierto (nuevo) |
| H-21 | **Baja** | 3 | `downloadCsv` no neutraliza `= + - @`: un nombre de sucursal/producto/camarera como `=HYPERLINK(…)` se ejecuta al abrir el CSV en Excel; latente (reportes simulados) | regla `csv-download-without-formula-guard`; `node-csv-2026-12-18.txt` | Anteponer `'` a celdas que empiecen por `= + - @ \t \r` | Abierto (nuevo) |
| H-23 | **Baja** | 2/3/4 | 15 records sensibles sin `toString()` redactado: `ChangePasswordRequest` imprimiría ambas contraseñas, y los de check-in/reserva/estancia la placa (`LoginRequest` y `CreateUserRequest` sí lo hacen). Hoy no se registran; un log futuro lo filtraría | regla `record-sensitive-without-tostring` (16 hallazgos) | Redefinir `toString()` o usar un tipo `Secret` | Abierto (nuevo) |
| H-10 | **Media** | — | **La suite del equipo está roja (14 errores)**: `BillingUseCaseIntegrationTests` (8) y `DbBillingRepositoryIntegrationTests` (1) borran filas y V15 lo prohíbe (`RN081`); `PricingIntegrationTests` (5) hace `DELETE FROM rate` y las estancias de V23 lo bloquean por clave foránea. Fallan solos. Es evidencia de que el bloqueo funciona, pero ningún PR puede pasar en verde. Docs desactualizadas (`identity-security.md`, `postman.md:88`) | `./mvnw test`; `BillingUseCaseIntegrationTests.java:72-103`; `PricingIntegrationTests.java:51` | Limpiar con datos de sufijo único sin borrar o con `TRUNCATE … CASCADE` sobre un contenedor propio | Abierto |
| H-03 | **Baja** | 2 | `anyRequest().authenticated()` es permisivo por defecto; 23 rutas dependen solo del caso de uso (p. ej. `POST /api/pricing/quote`, reservas, cajas, cobros, pagos, `stays/check-in`), y la validación del cuerpo corre antes que el rol (un rol sin permiso con cuerpo inválido recibe 400). La regla de lectura solo cubre `GET` (`HEAD` depende del caso de uso: hoy 403 en todas las combinaciones probadas) | `SecurityConfiguration.java:45-66`; `AccessControlIntegrationTests` (guardián) | Cerrar con `denyAll()` y rutas explícitas; mantener el guardián | **Mitigado** por prueba guardiana |
| H-08 | **Baja** | 3 | Sin `Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy`; sin TLS ni HSTS (los aporta el proxy) | `probe-2026-12-18.txt` | Cabeceras en `HttpSecurity.headers(...)` o en el proxy | Abierto |
| H-09 | **Baja** | 3 | `db/script.sql` (heredado, no lo ejecuta Flyway): `gen_salt('bf')` por defecto, `CHECK` solo por prefijo, `DROP TABLE … CASCADE`, contraseña demo | `db/script.sql:10,32,61` | Eliminarlo o marcarlo obsoleto | Abierto |
| H-12 | **Baja** | 3 | `.env` 644; imágenes sin digest; wrapper Maven sin checksum; sin `HEALTHCHECK`; en el frontend la reimpresión de un comprobante no se marca como "COPIA" y la anulación de un cobro no pide motivo | `stat`; `Dockerfile:2,13` | `chmod 600 .env`; fijar digests y checksum; `HEALTHCHECK` | Abierto |
| H-15 | **Baja** | 2/5 | Billing ya **no** confía en el cliente: el check-out calcula consumo, depósito y hora en el servidor (`CheckOutRequest` solo trae método y monto opcional del abono); `cashRegisterShiftId` sale del principal | `StaysUseCase.java:155-194`; `StayPaymentFlowSecurityIntegrationTests` | — | **Cerrado** (queda el oráculo → H-17) |

Controles verificados como correctos: BCrypt 12 con sal aleatoria; tokens opacos de 43 caracteres con SHA-256 en BD; expiración 30 min y bloqueo tras 5 fallos; credenciales solo por cabecera (query y cookie → 401); errores `{"code": …}` sin trazas ni SQL; BD: `DELETE` bloqueado en 9 tablas monetarias y bitácora inmutable; actor registrado en cajas, cargos, pagos, estancias, pedidos, reservas y reembolsos; **matriz de roles completa sin fugas** (Camarera/Cocina reciben 403 en todo lo ajeno); aislamiento entre sucursales en cajas, cargos, estancias, reservas y pagos; placa enmascarada en tablero/SSE y por rol en reservas, sin llegar a bitácora, cargos, cocina ni limpieza; sin fotos ni documentos; cargos calculados en el servidor con `BigDecimal`/`HALF_UP` y `CHECK` de coherencia; un cargo emitido por estancia; abono acotado al saldo; cierre de caja con comentario obligatorio ante diferencia y reapertura solo de Gerencia con motivo; la tabla de productos y pedidos acotados por el caso de uso; el gerente ve el tablero de otras sucursales (documentado como intencional, incoherente con caja y cobros: confirmar).

## 6. Repetición (re-test)

| Corrida | Fecha | Base | Resultado |
|---|---|---|---|
| 1 | 2026-12-14 | backend `1095643` | Semgrep backend 25 / 7 sitios (todos FP); frontend 1. 787 pruebas propias en verde. Criterio 5 **no cumple** |
| 2 | 2026-12-16 | backend `2c88c2c` | Semgrep backend 44 / 10 sitios (FP); frontend 1. 1035 pruebas propias; criterio 5 **parcial**; H-13, H-14, H-15 |
| 3 | 2026-12-18 | backend `2552ff4`, frontend `3f03243` | Semgrep backend 206 (65 sitios SQL FP, 9 claves FP, 5 en tests FP, **23 de reglas propias con 7 reales**); frontend 8 (reglas propias). 1646 pruebas propias en verde (15 de brechas omitidas que, activadas, fallan en 23 casos). **Criterio 4 cumple por HTTP; criterio 5 parcial: el actor se registra, pero H-16 permite quedarse el efectivo.** Nuevos H-16 a H-23; H-01 empeora; H-15 cerrado; H-05 baja a Baja |
| 4 | _pendiente_ | — | Tras corregir H-16, H-04, H-01, H-02, H-11, H-13, H-18, H-06, H-07 |

Para la corrida 4: ejecutar §7; **correr el modo brechas** y confirmar que las 15 pruebas pasan a verde (si alguna sigue en rojo el hallazgo sigue abierto); añadir a la matriz los endpoints nuevos (el guardián fallará hasta que lo hagan); cuando exista el endpoint de **ingresos/reportes** y la **API de bitácora**, probar que Camarera/Cocina reciben 403, que la bitácora no expone contraseñas ni placas, y que cada anulación lleva motivo y actor.

Pendiente de decisión del equipo: los 65 sitios SQL se pueden silenciar con `// nosemgrep: <regla> -- motivo` y pasar el CI a modo bloqueante (`SEMGREP_FAIL=1`; hoy el workflow solo informa). No se modificó ningún archivo de `src/main` ni del frontend.

## 7. Cómo reproducir

```bash
# Estático (cada repo)
qa/semgrep/scan.sh                          # evidencia en docs/qa/evidence/ (SARIF=1 agrega el .sarif)
SEMGREP_FAIL=1 qa/semgrep/scan.sh           # sale con 1 si hay hallazgos (modo CI)
docker run --rm -v "$PWD:/src" -w /src semgrep/semgrep:1.189.0 semgrep test qa/semgrep/rules   # reglas propias (cada repo)

# Dinámico (requiere Docker y JDK 25)
JAVA_HOME=/usr/lib/jvm/java-25-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-25-openjdk ./mvnw test -Dqa.knownGaps=true \
    -Dtest='com.sevennstack.autostay.security.*Tests'    # brechas: deben pasar a verde al corregir

# Caja negra y esquema: stack desechable, con un .env temporal FUERA del repo
docker compose -p autostay-qa --env-file /ruta/qa.env up -d --build
QA_ADMIN_PASSWORD=<clave de admin del README> QA_DEMO_PASSWORD=<clave de V23> qa/security/probe.sh
QA_ENV_FILE=/ruta/qa.env qa/security/schema-check.sh
docker compose -p autostay-qa --env-file /ruta/qa.env down -v --rmi local
```

Notas: Semgrep en un repo git solo analiza archivos **rastreados** (un archivo nuevo sin `git add` no se escanea). El sondeo bloquea la cuenta `admin` y abre 100 flujos SSE a propósito (H-06, H-18): usarlo solo contra el stack `autostay-qa`. Las pruebas JUnit y el sondeo escriben en contenedores efímeros; las tablas monetarias ya no admiten `DELETE`, por eso las pruebas no limpian sus filas. Las clases de seguridad comparten un contenedor y cada una vacía `token_credential, user_account, branch … CASCADE` al empezar; no abrir flujos SSE reales en ellas (dejan hilos que consultan la BD y provocan *deadlock* con el `TRUNCATE`).
