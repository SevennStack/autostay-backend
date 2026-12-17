# EA-05 — Revisión de controles de seguridad sobre el sistema integrado

| | |
|---|---|
| Rol | QA y Seguridad |
| Repositorios | `autostay-backend` y `autostay-frontend` (rama `develop` en ambos) |
| Corrida 1 | 2026-12-14, backend `1095643` |
| Corrida 2 | 2026-12-16, backend `2c88c2c` (pricing, sucursales admin, billing, migraciones V10–V15 incl. `audit_log`) |
| Herramientas | Semgrep CE 1.188.0 (Docker), gitleaks (Docker), JUnit + Testcontainers (Postgres 18.7), `curl` y `psql` contra un stack desechable, `jshell` y `node` como consolas de exploración |
| Estado | **Corrida 2 completa. Pendiente la corrida 3 (repetición) tras las correcciones del equipo.** |

## 1. Alcance y método

Módulos con código en la corrida 2: `identity`, `rooms`, `pricing` (ahora con HTTP: cotización y tarifas), `billing` (**solo caso de uso y repositorio, sin endpoint**: no se puede alcanzar por HTTP todavía), `shared`. Siguen siendo solo `package-info.java`: `stays`, `reservations`, `orders`, `housekeeping`, `inventory`, `reporting`, `audit`. Sus tablas existen (V6–V15) pero ningún código las usa. Lo que depende de ellos queda *Bloqueado* y debe repetirse cuando aterrice.

Tres capas, porque Semgrep (análisis estático) no ve configuración dinámica ni reglas de negocio:

1. **Estática**: Semgrep sobre ambos repos y gitleaks sobre el historial git completo.
2. **Dinámica**: 1035 casos JUnit propios (`src/test/java/.../security/`, Testcontainers; 6 de ellos son brechas conocidas, omitidas por defecto) más sondeo de caja negra y consultas de esquema sobre un stack aislado `autostay-qa` (puerto 18080, base nueva, destruido al terminar; el stack de desarrollo en `:8080` no se tocó).
3. **Revisión manual** de código y migraciones para lo que ninguna herramienta decide (si un fragmento de SQL concatenado es seguro, quién queda en la bitácora, etc.).

## 2. Resultado por criterio de cierre

| # | Criterio | Corrida 1 | Corrida 2 | Resumen |
|---|---|---|---|---|
| 1 | Entradas inválidas rechazadas en servidor; consultas parametrizadas | Cumple | **Cumple** (con H-14) | Valores siempre con `?`; columnas y dirección de `ORDER BY` salen de enums o de listas blancas validadas en el constructor del record. Filtros hostiles en los listados y en el catálogo de tarifas, cuerpos inválidos en usuarios, sucursales y tarifas, y cotización: siempre 4xx o 200 vacío. Única excepción: fechas extremas en la cotización (H-14) |
| 2 | Hash con sal, expiración y acceso por rol; camarera no obtiene ingresos | Parcial | **Parcial** | Hash ✔ (`$2a$12$`, sal aleatoria), expiración ✔, acceso por rol ✔ en los 32 endpoints (matriz de 5 roles). **Sigue sin existir endpoint de ingresos**: la prueba literal está *Bloqueada*; hay una prueba guardiana que fallará si aparece uno sin regla de rol (H-03) |
| 3 | Secretos fuera de control de versiones, ambos repos y ejemplos | Cumple con observaciones | **Cumple con observaciones** | Sin secretos reales en archivos ni historial (gitleaks 0 fugas en 20 + 22 commits, Semgrep `p/secrets`). Observaciones: credencial demo sembrada (H-01), Swagger abierto en compose (H-02) |
| 4 | Placa enmascarada fuera de recepción/gerencia; sin fotos ni documentos | Parcial / Bloqueado | **Parcial / Bloqueado** | Sin columnas de foto ni documento ✔. El enmascarado **no está implementado**: ningún código toca la placa y ningún endpoint la devuelve (H-05) |
| 5 | Todo movimiento monetario con rastro, incluidas anulaciones | No cumple | **Parcial** (mejoró) | V15 agrega `audit_log`, disparadores de auditoría en 10 tablas, bloqueo de `DELETE` en 8 y bitácora inmutable ✔. Pero **el actor queda siempre en NULL** (nada en el backend ejecuta `set_config('app.user_id')`), las anulaciones siguen sin actor/fecha propios, y el dueño de las tablas puede saltarse todo (H-04) |

## 3. Semgrep: resultados y triage

Comando: `qa/semgrep/scan.sh` (imagen fijada `semgrep/semgrep:1.188.0`, `--metrics=off`; `SARIF=1` agrega el `.sarif`). Reglas del registry: `p/java`, `p/findsecbugs`, `p/owasp-top-ten`, `p/security-audit`, `p/sql-injection`, `p/secrets`, `p/dockerfile`, `p/docker-compose`, `p/github-actions` (backend); `p/javascript`, `p/typescript`, `p/owasp-top-ten`, `p/xss`, `p/secrets`, `p/github-actions` + reglas propias (frontend). `p/spring` **no existe** en el registry (404).

### Backend — corrida 2: 44 hallazgos (18 ERROR, 26 WARNING), ninguno real

208 archivos rastreados, 267 reglas, 0 errores de parseo. Evidencia: `docs/qa/evidence/semgrep-backend-2026-12-16.{txt,json}` (corrida 1: 25 hallazgos en 7 sitios, `…-12-14.*`).

| Categoría | Hallazgos | Sitios | Veredicto |
|---|---|---|---|
| SQL armado por concatenación (`SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE`, `SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING`, `CUSTOM_INJECTION-2`) | 36 | 10: `DbUserRepository:82,99`, `DbBranchRepository:75,82`, `DbRoomRepository:53,69`, `DbRoomTypeRepository:38`, `DbRateCatalogRepository:58,72`, `DbPricingRepository:83` | **Falso positivo en los 10.** Fragmentos constantes; valores siempre enlazados con `?`. Columna y dirección: enums `UserSort`, `RoomSort`, `BranchSort`, `SortDirection` o, en el catálogo de tarifas, `sort` contra `Set.of(...)` y `direction` contra `"ASC"`/`"DESC"` en el constructor de `RateCatalogQuery` (re-validado en el caso de uso). `DbRoomTypeRepository:38` solo genera marcadores `?`. `DbPricingRepository:83` es un literal partido en dos líneas |
| `HARD_CODE_KEY-2/-4` | 3 | `DbBillingRepository:25,26`, `RateCatalogQuery:14` | **Falso positivo**: son nombres de claves de configuración (`"monthly_visit_discount_min_visits"`) y de columnas (`"amount"`), no secretos |
| SQL concatenado dentro de pruebas del equipo | 5 | `BillingUseCaseIntegrationTests:166`, `DbBillingRepositoryIntegrationTests:100,106,108` | Ruido en pruebas; sin entrada externa |

La seguridad **no depende de Semgrep sino de propiedades que ahora tienen pruebas** (`InputValidationIntegrationTests`, `PricingAndBranchValidationIntegrationTests`): ningún identificador SQL viene de texto del cliente y los valores van enlazados. Mientras los 10 sitios no se justifiquen con `// nosemgrep: <regla> -- motivo`, el workflow de CI debe quedar en modo informe.

Lo que Semgrep **no** encontró y la revisión manual sí: contraseña demo (H-01), `anyRequest().authenticated()` permisivo (H-03), falta de actor en la bitácora (H-04), ediciones de tarifa en el mismo día (H-13), todo lo que es regla de negocio.

### Frontend — corrida 2: 1 hallazgo (regla propia)

46 archivos, 141 reglas. **El registry no analiza plantillas `.vue`** (se agregaron pantallas de usuarios y paginación; los 0 hallazgos del registry no las cubren). Reglas propias con pruebas (`semgrep test qa/semgrep/rules` → 2/2): `autostay.vue-html-sink` (`v-html`/`innerHTML` en `.vue`: 0) y `autostay.web-storage-write`, que marca `src/stores/auth.js:19` → **H-07**. Barrido manual de sinks (`eval`, `new Function`, `document.write`, `localStorage`…): nada nuevo. El formulario de usuarios usa `autocomplete="new-password"`, borra la contraseña tras enviar y valida mínimo 8.

### Otras verificaciones estáticas
- **gitleaks** (`--log-opts=--all`, valores redactados): backend 20 commits, frontend 22 commits, sin fugas (`gitleaks-2026-12-16.txt`). El valor real de `POSTGRES_PASSWORD` del `.env` local tiene 0 coincidencias en historial, archivos rastreados y en toda la evidencia generada.
- `.env` ignorado y sin versionar en ambos repos; `.env.example` solo trae marcadores.
- Reglas propias y workflows: `semgrep scan --validate`, `semgrep test`, `actionlint` (0 avisos).
- Los propios archivos de QA se escanean limpios (`qa/`, workflows, pruebas de seguridad: 0 hallazgos).

## 4. Pruebas dinámicas (corrida 2)

`./mvnw test` con JDK 25: **1109 pruebas, 0 fallos, 9 errores, 6 omitidas**. Los 9 errores son pruebas del equipo (H-10), no mías: fallan igual al ejecutarlas solas. Las 6 omitidas son las pruebas de brechas conocidas.

| Clase | Casos | Qué comprueba |
|---|---|---|
| `AccessControlIntegrationTests` | 214 | 30 endpoints × sin token → 401; 5 roles × 30 endpoints (los roles sin permiso reciben 403 **y ningún dato**); `HEAD` a rutas de lectura; recepcionista confinada a su sucursal; gerente lee otra sucursal pero no administra; Camarera/Cocina contra 8 rutas de ingresos candidatas; **guardián**: falla si aparece un endpoint `/api/**` sin fila en la matriz. En la corrida 2 **falló con los 11 endpoints nuevos** hasta agregarlos a la matriz (funciona como se diseñó) |
| `InputValidationIntegrationTests` | 639 | 4 listados × 11 filtros × 14 payloads (SQLi, `pg_sleep`, `%`, `_`, JNDI, XSS, traversal): solo 200/400, sin filtrar internos, sin latencia, tablas intactas, `q` nunca ensancha el resultado; 16 cuerpos inválidos de alta de usuario; asignación masiva; 405/415/400 sin fugas |
| `PricingAndBranchValidationIntegrationTests` | 172 (1 omitida) | `PUT /api/admin/rates` con 20 cuerpos inválidos (0, negativos, 3 decimales, 9 dígitos, `1e999999999`, texto, nulos, `isoDay` 0/8, porcentaje > 100, listas vacías, duplicados): 4xx y el catálogo no cambia; `PUT /room-types/{id}`; filtros hostiles de `/rates/catalog` (8 × 14); alta de sucursales inválidas; recepcionista busca sucursales hostilmente y nunca ve la otra sucursal; cotizaciones inválidas |
| `AuditTrailIntegrationTests` | 10 (5 omitidas) | Lo que **sí** garantiza la BD (verde): cargos, pagos y su anulación quedan en `audit_log` con valores viejo/nuevo y motivo; con `set_config('app.user_id')` el disparador registra al actor; `DELETE` sobre `payment`, `charge`, `stay` y `cash_register_shift` falla con `RN081`; `audit_log` rechaza `UPDATE`/`DELETE` con `RN082`; los disparadores cubren las 10 tablas. **Brechas conocidas** (solo con `-Dqa.knownGaps=true`, deben fallar hoy) |

**Modo brechas** (`./mvnw test -Dqa.knownGaps=true -Dtest='AuditTrailIntegrationTests,PricingAndBranchValidationIntegrationTests'`): hoy fallan 6 pruebas, y son exactamente los hallazgos abiertos:

| Prueba | Hallazgo | Qué demuestra |
|---|---|---|
| `gap_chargeCreatedThroughTheUseCaseRecordsTheActorInTheAuditLog` | H-04 | un cargo creado con `BillingUseCase` deja `audit_log.user_id = NULL` |
| `gap_rateChangesThroughTheApiRecordTheAdministrator` | H-04 | un cambio de tarifa del administrador por la API deja `user_id = NULL` |
| `gap_voidsRecordActorTimestampAndReasonInTheirOwnRow` | H-04 | `payment`, `charge`, `stay`, `reservation` no tienen `voided_by`/`voided_at`; `payment` ni siquiera tiene motivo |
| `gap_theApplicationRoleCannotBypassTheTriggers` | H-04 | el rol de la aplicación puede ejecutar `TRUNCATE audit_log` (dentro de una transacción que se revierte) |
| `gap_sameDayRateEditsDoNotRewriteTheRateOfAnExistingStay` | H-13 | tras la 2.ª edición del día, el cargo de una estancia creada con 102,00 leería 103,00 |
| `gap_extremeQuoteDatesAreRejectedCleanly` | H-14 | año +999999999 → `DateTimeException` sin manejar |

**Las pruebas muerden** (corrida 1, copia temporal del proyecto, no el árbol real): con `q` concatenado en `DbBranchRepository` fallan 3 casos de "q debe ser literal" y 2 dan error SQL; con un `GET /api/reports/income` sin restricción fallan el guardián y los casos de Camarera y Cocina.

**Sondeo de caja negra** (`qa/security/probe.sh` → `probe-2026-12-16.txt`) y **esquema** (`qa/security/schema-check.sh` → `schema-2026-12-16.txt`), sobre un stack nuevo en `2c88c2c`. **Consolas** (`jshell`, `node`): sal aleatoria de BCrypt (`$2a$12$`), token de 43 caracteres con digest SHA-256, `UserSort`/`RoomSort` rechazan `id; DROP TABLE…`, `password_hash`, `ID`, `u.id`; el filtro `redirect` del login rechaza `//host`, `https:` y `javascript:` (acepta `/\host` y `/%2F/host`, informativo: `router.replace` solo navega dentro de la SPA).

## 5. Hallazgos

Severidad: **Alta** = criterio de cierre incumplido o explotable con impacto directo; **Media** = debilidad real con mitigaciones parciales; **Baja** = endurecimiento o higiene.
Estado: *Abierto* · *Parcial* (mejoró, no cerrado) · *Mitigado* · *Bloqueado* (no verificable aún).

| ID | Sev. | Crit. | Hallazgo | Evidencia | Recomendación | Estado (c2) |
|---|---|---|---|---|---|---|
| H-04 | **Alta** | 5 | **La bitácora no dice quién.** V15 resolvió el "qué" y el "cuándo" en la BD, pero: (a) nada en `src/main` ejecuta `set_config('app.user_id', …)`, así que todas las filas de `audit_log` quedan con `user_id = NULL` (observado: 4 `UPDATE` de `rate` y 1 de `overtime_rate`, todas sin usuario); (b) las anulaciones siguen sin `voided_by`/`voided_at` y `payment` sin motivo; (c) el usuario de la aplicación es dueño de las tablas y superusuario (`es_superusuario = t`, `puede_truncar_audit_log = t`): `TRUNCATE` (no dispara los triggers de fila) o `DISABLE TRIGGER` borran todo; (d) sin auditar: `user_account`, `branch`, `room`, `surcharge_day`, `system_configuration`, `product`, `payment_method`, inventario, `DELETE` de `rate`/`overtime_rate`; (e) `payment.reference` y filas completas se copian como JSON | `AuditTrailIntegrationTests` (modo brechas); `schema-2026-12-16.txt` (§C5); `V15__audit_log.sql:18-21,44-58`; `grep set_config src/main` → 0 | Establecer el actor en cada transacción (aspecto/`TransactionSynchronization` que ejecute `SELECT set_config('app.user_id', ?, true)` desde el principal autenticado) y probar que `audit_log.user_id` nunca es NULL; agregar `voided_by`, `voided_at` y motivo obligatorio en las 4 tablas; rol de aplicación **no dueño y no superusuario** (`REVOKE TRUNCATE`, sin `ALTER TABLE`), migraciones con otro rol; extender disparadores a las tablas listadas | **Parcial** |
| H-01 | **Alta** si se despliega | 3 | Cuenta `admin` / `admin1234` (Administrador) la crea la migración V1 en todo entorno, sin cambio forzado. La contraseña también es el ejemplo de OpenAPI, README, Postman y tests. Reverificado: el login funciona en un stack limpio | `V1…sql:37-38`; `LoginRequest.java:11-12`; `probe-2026-12-16.txt` (§H-01) | Quitar el seed de V1 en entornos reales: primer admin por variable de entorno con cambio en primer login; retirar la contraseña del `@Schema` | Abierto |
| H-02 | **Media** | 3 | `compose.yaml:7` fija el perfil `local`, que abre Swagger UI y `/v3/api-docs` sin autenticación (ahí se publica la contraseña demo) | `compose.yaml:7`; `SecurityConfiguration.java:37-40`; `probe-2026-12-16.txt` (HTTP 200 sin token) | Perfil `local` solo para desarrollo; otro perfil en despliegue, o proteger/deshabilitar la documentación | Abierto |
| H-13 | **Media** | 5 | **Editar tarifas el mismo día reescribe el historial.** `DbPricingRepository.saveRate` (L214-217) hace `UPDATE rate SET amount` cuando la vigencia actual empieza hoy; billing lee el precio por `stay.rate_id → rate` (`DbBillingRepository:113-115`), así que una estancia ya creada se cobra con el precio nuevo. Pasa de inmediato tras el despliegue: las tarifas sembradas por V10 tienen `valid_from` = día de la migración, y la primera edición del administrador las actualizó **en sitio** (0 versiones nuevas) | `gap_sameDay…` (102,00 → 103,00); `schema-2026-12-16.txt` (§H-13: 1 versión por tarifa); `audit_log`: 4 `UPDATE` de `rate` | Insertar siempre una versión nueva (y cerrar la anterior) o guardar el precio como copia en `stay`/`charge` | Abierto |
| H-11 | **Media** (antes Baja) | — | Cualquier error que Spring reenvía a `/error` llega a la cadena de seguridad sin autenticación y se responde **401** aunque el token sea válido: ruta inexistente, método no permitido y **excepciones sin manejar**. El frontend trata todo 401 (salvo login) como sesión vencida y **cierra la sesión** (`http.js:24-30`), y el 500 real queda escondido. Reproducido con cotización de año extremo (H-14): `POST /api/pricing/quote` → 401 con token válido | `probe-2026-12-16.txt` (`/api/no-existe`, `PATCH /api/branches`, cotización +999999999 → 401) | Permitir el despacho de errores (`.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`) y agregar un `@ExceptionHandler(Exception.class)` que responda `{"code":"internal_error"}` con 500 | Abierto |
| H-05 | **Media** | 4 | Enmascarado de placa no implementado, `customer.license_plate` en texto plano. Ningún código toca la placa ni la devuelve (revisado con grep en `src/main`) | `V6__customer_checkout.sql`; `schema-2026-12-16.txt` (§C4) | Enmascarar **en el servidor** al construir la respuesta según el rol (completa solo para Recepcionista y Gerente), también en búsquedas, filtros y exportes | **Bloqueado**: repetir al integrar `stays`. Prueba: Camarera/Cocina/Administrador reciben `P-***34`; Recepcionista/Gerente la placa; ningún listado/reporte la devuelve completa a otros roles |
| H-06 | **Media** | 2 | Sin límite de intentos por IP (12 logins fallidos, ningún 429); el bloqueo por cuenta (5 fallos / 10 min) permite que **un tercero sin credenciales deje fuera al administrador** (reproducido). Sin vida máxima del token ni purga de `token_credential` | `probe-2026-12-16.txt` (§H-06) | Limitar por IP + usuario con retroceso exponencial; vida absoluta del token; purga de credenciales vencidas | Abierto |
| H-07 | **Media** | 2/3 | El frontend guarda el token en `sessionStorage`; cualquier XSS lo lee. `docs/identity-security.md:68` indica memoria. Mitigaciones: sin `v-html` ni sinks DOM, Vue escapa texto | Semgrep propia `autostay.web-storage-write` en `src/stores/auth.js:19` | Token solo en memoria, o cookie `HttpOnly` + CSRF, o CSP estricta (H-08) | Abierto |
| H-10 | **Media** (antes Baja) | — | **La suite del equipo está roja**: 9 errores en `BillingUseCaseIntegrationTests` (8) y `DbBillingRepositoryIntegrationTests` (1). Su `tearDown` hace `DELETE FROM charge/stay/cash_register_shift`, y V15 ahora lo prohíbe (`RN081`). Es evidencia de que el bloqueo funciona, pero deja los tests de billing sin limpieza. Se corrigió el test de Swagger (ya pasa). Docs desactualizadas: `identity-security.md`, `postman.md:88` | `./mvnw test`; `BillingUseCaseIntegrationTests.java:72-103` | Limpiar con `TRUNCATE … CASCADE` o datos con sufijo único sin borrar; actualizar docs. No se modificó: es código de otro integrante | Abierto |
| H-03 | **Baja** | 2 | `anyRequest().authenticated()` es permisivo por defecto: un endpoint nuevo queda abierto a **todos** los roles salvo que se agregue a mano. Caso real: `POST /api/pricing/quote` no tiene regla de URL; la protege solo la primera línea de `PricingUseCase.quote` (A/M/R; Camarera/Cocina → 403). Además la validación del cuerpo corre antes que el rol: un cuerpo inválido da 400 a un rol sin permiso. La regla de lectura solo cubre `GET` (`HEAD` depende del caso de uso: hoy 403) | `SecurityConfiguration.java:43-45`; `AccessControlIntegrationTests` (guardián) | Cerrar con `denyAll()` y rutas explícitas, o agregar `/api/pricing/**` a `hasAnyRole`; mantener el guardián | **Mitigado** por prueba guardiana |
| H-14 | **Baja** | 1 | La cotización acepta fechas sin rango: año `+999999999` produce `DateTimeException` sin manejar (500, y 401 al cliente por H-11); estancias de años devuelven importes absurdos sin tope | `gap_extremeQuoteDates…`; `probe-2026-12-16.txt` | Validar rango de fechas y duración máxima en `PricingQuoteRequest`; manejador genérico (H-11) | Abierto |
| H-15 | **Baja** (preventivo) | 2/5 | Billing, aún sin HTTP: `consumptionAmount`, `appliedDeposit` y `checkOutAt` los dicta el llamador (sin tope superior: desborda `NUMERIC(10,2)`; `checkOutAt` retroactivo evita horas extra); `validateStay` verifica estado antes que sucursal, así que una recepcionista distingue 404/409/403 de estancias ajenas y bloquea la fila (`FOR UPDATE`) antes de autorizar | `BillingUseCase.java:79-82,141-177`; `docs/billing-checkout-integration.md:21-23,34` | Al exponer el endpoint: calcular consumo, depósito y hora en el servidor; comprobar sucursal antes que estado y responder igual a "no existe" y "otra sucursal" | Abierto (revisar al integrar) |
| H-08 | **Baja** | 3 | Faltan `Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy`; sin TLS ni HSTS (los aporta el proxy) | `probe-2026-12-16.txt` (§H-08) | Cabeceras en `HttpSecurity.headers(...)` o en el proxy; HTTPS fuera de local | Abierto |
| H-09 | **Baja** | 3 | `db/script.sql` (heredado, no lo ejecuta Flyway): `gen_salt('bf')` con costo por defecto, `CHECK` solo por prefijo, `DROP TABLE … CASCADE`, contraseña demo | `db/script.sql:10,32,61` | Eliminarlo o marcarlo obsoleto | Abierto |
| H-12 | **Baja** | 3 | Higiene: `.env` con permisos 644 en ambos repos; imágenes base sin digest; wrapper Maven sin `distributionSha256Sum`; sin `HEALTHCHECK`; sin CI ni escáner (resuelto en borrador: `.github/workflows/semgrep.yml`) | `stat`; `Dockerfile:2,13`; `maven-wrapper.properties` | `chmod 600 .env`; fijar digests y checksum; `HEALTHCHECK`; activar el workflow | Abierto |

Controles verificados como correctos: BCrypt 12 con sal aleatoria; tokens opacos de 43 caracteres de los que solo se guarda el SHA-256 (3/3 `todos_son_sha256_hex`); expiración por inactividad de 30 min y bloqueo tras 5 fallos; errores `{"code": …}` sin mensajes, trazas ni SQL; BD: `DELETE` bloqueado en 8 tablas monetarias y bitácora inmutable; sin campos de foto ni documento de identidad; sin logging de credenciales; cargos calculados en el servidor con `BigDecimal`/`HALF_UP` y `CHECK` de coherencia del total, un cargo emitido por estancia (índice único parcial) y caja validada (abierta, del cajero y de la sucursal); número de recibo `CHG-` + 16 hex de UUID aleatorio; DTO de login/usuario ocultan la contraseña en `toString`; `GET /api/branches` ya no expone dirección ni teléfono a gerente/recepción y confina a la recepcionista a su sucursal; el gerente ve todas las sucursales (por diseño: confirmar).

## 6. Repetición (re-test)

| Corrida | Fecha | Commit | Resultado |
|---|---|---|---|
| 1 | 2026-12-14 | backend `1095643` | Semgrep backend 25 hallazgos (7 sitios, todos FP); frontend 0 + 1 propio. 787 pruebas propias en verde; 1 falla del equipo (Swagger). 12 hallazgos |
| 2 | 2026-12-16 | backend `2c88c2c` | Semgrep backend 44 (10 sitios SQL + 3 claves + 5 en tests, todos FP); frontend 1 propio (H-07). 1029 pruebas propias en verde y 6 de brechas omitidas que, activadas, fallan como se espera; suite total 1109 con 9 errores del equipo (H-10). **Criterio 5 pasó de No cumple a Parcial**; nuevos H-13, H-14, H-15; H-11 sube a Media |
| 3 | _pendiente_ | — | Tras corregir H-04, H-01, H-02, H-13, H-11, H-06, H-07 |

Para la corrida 3: ejecutar §7; anotar qué IDs pasan a *Cerrado*; **correr el modo brechas** y confirmar que las 6 pruebas pasan a verde (si alguna sigue en rojo, el hallazgo sigue abierto); cuando `stays`, `billing` (HTTP) y `audit` existan, **extender** (no reescribir): agregar sus endpoints a la matriz (el guardián fallará hasta que lo hagan), probar el enmascarado de placa por rol, que cada pago y cada anulación deje evento con actor y fecha, y que un cargo no acepte `consumptionAmount`/`appliedDeposit` del cliente.

Pendiente de decisión del equipo: los 10 sitios SQL se pueden silenciar con `// nosemgrep` y un motivo para pasar el CI a modo bloqueante (`SEMGREP_FAIL=1`; hoy el workflow solo informa). No se modificó ningún archivo de `src/main`.

## 7. Cómo reproducir

```bash
# Estático (cada repo)
qa/semgrep/scan.sh                          # evidencia en docs/qa/evidence/ (SARIF=1 agrega el .sarif)
SEMGREP_FAIL=1 qa/semgrep/scan.sh           # sale con 1 si hay hallazgos (modo CI)
docker run --rm -v "$PWD:/src" -w /src semgrep/semgrep:1.188.0 semgrep test qa/semgrep/rules   # frontend

# Dinámico (requiere Docker y JDK 25)
JAVA_HOME=/usr/lib/jvm/java-25-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-25-openjdk ./mvnw test -Dqa.knownGaps=true \
    -Dtest='AuditTrailIntegrationTests,PricingAndBranchValidationIntegrationTests'   # brechas: deben pasar a verde al corregir

# Caja negra y esquema: stack desechable, con un .env temporal FUERA del repo
docker compose -p autostay-qa --env-file /ruta/qa.env up -d --build
QA_ADMIN_PASSWORD=<contraseña demo del README> qa/security/probe.sh
QA_ENV_FILE=/ruta/qa.env qa/security/schema-check.sh
docker compose -p autostay-qa --env-file /ruta/qa.env down -v --rmi local
```

Notas: Semgrep en un repo git solo analiza archivos **rastreados** (un archivo nuevo sin `git add` no se escanea). El sondeo bloquea la cuenta admin a propósito (H-06): usarlo solo contra el stack `autostay-qa`. Los datos de las pruebas JUnit viven en un contenedor efímero; las tablas monetarias ya no admiten `DELETE`, por eso las pruebas no limpian sus filas.
