# Tarifas: contrato para frontend — HU-01-03

Base local: `http://localhost:8080`. Enviar `Authorization: Bearer <token>` en todas las solicitudes y `Content-Type: application/json` cuando haya cuerpo. Esta entrega corresponde únicamente al backend.

## 1. Reglas del enunciado

El tarifario es **global para la cadena**, por tipo de habitación y turno; no se define una tarifa distinta por sucursal. Todos los importes son quetzales (GTQ, Q), con hasta dos decimales.

| Tipo | 3 horas | 6 horas | 12 horas | Noche, 22:00–06:00 | Hora extra |
|---|---:|---:|---:|---:|---:|
| Estándar | 120.00 | 200.00 | 300.00 | 350.00 | 40.00 |
| Jacuzzi | 180.00 | 300.00 | 450.00 | 500.00 | 60.00 |
| Suite | 250.00 | 400.00 | 600.00 | 700.00 | 80.00 |

Estos **15 importes** están en la migración `V10__seed_pricing_reference_data.sql`, no en constantes Java. Los cuatro turnos y sus horarios también se leen de BD. La configuración inicial aplica **20 % de viernes a domingo** sobre el turno y la hora extra; de lunes a jueves, 0 %. El porcentaje se envía como `20`, no `0.20`.

Las tarifas de turno son importes completos, no precios por hora. La hora extra sí es un precio horario: después de 10 minutos de tolerancia, el motor cobra todo el excedente por fracciones de 15 minutos redondeadas hacia arriba (RN-02).

## 2. Endpoints y permisos

| Método y ruta | Función | Respuesta |
|---|---|---|
| `GET /api/admin/rates` | Configuración completa vigente para el editor | 200, objeto de configuración |
| `PUT /api/admin/rates` | Definir tarifas de todos los tipos y recargos diarios | 200, configuración guardada |
| `GET /api/admin/rates/catalog` | `findAll`: listar tarifas con filtros y paginado | 200, página |
| `GET /api/admin/rates/room-types/{roomTypeId}` | Consultar los cinco precios de un tipo | 200, objeto individual |
| `PUT /api/admin/rates/room-types/{roomTypeId}` | Definir/reemplazar los cinco precios de un tipo | 200, objeto individual |
| `POST /api/pricing/quote` | Cotizar con la configuración de BD | 200, desglose calculado |

Todos los endpoints `/api/admin/rates/**` requieren **Administrador**; el servidor rechaza los demás roles. La cotización está disponible para Administrador, Gerente y Recepcionista.

**Solo `GET /api/admin/rates/catalog` acepta filtros, ordenamiento y paginación.** El GET de configuración es un agregado pequeño y completo para el formulario (3 tipos, 4 turnos, 15 precios y 7 días), no un `findAll`. La consulta individual, las escrituras y la cotización no reciben filtros ni metadatos de paginación. Las respuestas deshabilitan caché con `Cache-Control: no-store`.

Se usa PUT para definir o actualizar los precios necesarios: crea los que falten o versiona los existentes. El enunciado requiere mantener los cinco precios por tipo; no se expone borrado de tarifas que deje incompleto el catálogo.

## 3. Configuración completa

```js
const { data: configuration } = await http.get('/api/admin/rates')
```

Forma de la respuesta (los arreglos del ejemplo se abrevian):

```json
{
  "roomTypes": [
    { "id": 1, "name": "Estándar", "description": "Cama matrimonial y garaje privado" }
  ],
  "stayShifts": [
    { "id": 1, "code": "3H", "name": "3 horas", "durationMinutes": 180, "startTime": null, "endTime": null },
    { "id": 4, "code": "NIGHT", "name": "Noche", "durationMinutes": 480, "startTime": "22:00:00", "endTime": "06:00:00" }
  ],
  "rates": [
    { "roomTypeId": 1, "stayShiftId": 1, "amount": 120.00, "validFrom": "2026-12-16" }
  ],
  "overtime": [
    { "roomTypeId": 1, "hourlyAmount": 40.00, "validFrom": "2026-12-16" }
  ],
  "surchargeDays": [
    { "isoDay": 1, "name": "Lunes", "percentage": 0.00 },
    { "isoDay": 5, "name": "Viernes", "percentage": 20.00 }
  ]
}
```

Los IDs y fechas son ejemplos. Resolver los IDs con la respuesta, usando el `code` del turno cuando corresponda. Mostrar duración y horario desde `stayShifts`, sin escribirlos como constantes de frontend. Días ISO: lunes=1, ..., domingo=7.

El PUT completo exige exactamente una tarifa por combinación tipo/turno, una hora extra por tipo y los siete recargos diarios, sin duplicados. Con los datos de demo: 12 tarifas, 3 horas extra y 7 días.

```js
const body = {
  rates: configuration.rates.map(({ roomTypeId, stayShiftId, amount }) => ({
    roomTypeId, stayShiftId, amount,
  })),
  overtime: configuration.overtime.map(({ roomTypeId, hourlyAmount }) => ({
    roomTypeId, hourlyAmount,
  })),
  surchargeDays: configuration.surchargeDays.map(({ isoDay, percentage }) => ({
    isoDay, percentage,
  })),
}
const { data: saved } = await http.put('/api/admin/rates', body)
```

Usar este endpoint para cambiar los recargos diarios junto con el tarifario completo. Enviar únicamente los campos de escritura, no `validFrom`, nombres, IDs de versiones ni horarios.

## 4. Consulta y edición por tipo

```http
GET /api/admin/rates/room-types/1
```

Devuelve `roomType` (objeto con `id`, `name`, `description`), `stayShifts` (los cuatro turnos con horario), `rates` (las cuatro tarifas vigentes del tipo) y `overtime` (objeto con `roomTypeId`, `hourlyAmount`, `validFrom`). Si un tipo existente aún no tiene precios, `rates` puede estar vacío y `overtime` ser `null`; el PUT permite definirlos.

```http
PUT /api/admin/rates/room-types/1
```

```json
{
  "rates": [
    { "stayShiftId": 1, "amount": 120.00 },
    { "stayShiftId": 2, "amount": 200.00 },
    { "stayShiftId": 3, "amount": 300.00 },
    { "stayShiftId": 4, "amount": 350.00 }
  ],
  "hourlyAmount": 40.00
}
```

Los cuatro turnos y la hora extra son obligatorios. No enviar `roomTypeId` en el JSON: se toma de la ruta. No modifica otros tipos ni los recargos diarios. Este es el endpoint recomendado para guardar la edición de un solo tipo sin reenviar los otros diez precios.

Los importes deben estar entre `0.01` y `99999999.99`, con máximo dos decimales. Los recargos diarios admiten de `0` a `100`, con máximo dos decimales. Se rechazan campos obligatorios ausentes, elementos nulos, referencias inválidas y turnos duplicados/incompletos.

## 5. Listado paginado (`findAll`)

```http
GET /api/admin/rates/catalog?roomTypeId=1&kind=SHIFT&page=0&size=20&sort=amount&direction=ASC
```

| Parámetro | Valores / significado | Predeterminado |
|---|---|---|
| `roomTypeId` | Entero positivo, tipo exacto | Todos |
| `stayShiftId` | Entero positivo, turno exacto; excluye hora extra | Todos |
| `kind` | `SHIFT` o `OVERTIME` | Ambos |
| `asOfDate` | Fecha de vigencia `yyyy-MM-dd` | Hoy según reloj UTC del servidor |
| `page` | Entero desde 0 | `0` |
| `size` | Entero de 1 a 100 | `20` |
| `sort` | `id`, `roomTypeId`, `stayShiftId`, `amount`, `validFrom` | `roomTypeId` |
| `direction` | `ASC` o `DESC` | `ASC` |

Los filtros se combinan con **AND** y se ejecutan en PostgreSQL. `kind=OVERTIME` junto con `stayShiftId` devuelve una página vacía. Un ID positivo de filtro sin coincidencias también devuelve una página vacía. Omitir filtros sin valor; no enviar `"ALL"`, `"null"` o `"undefined"`.

Respuesta de ejemplo:

```json
{
  "content": [
    {
      "id": 1,
      "kind": "SHIFT",
      "roomTypeId": 1,
      "roomType": "Estándar",
      "stayShiftId": 1,
      "stayShiftCode": "3H",
      "stayShift": "3 horas",
      "amount": 120.00,
      "validFrom": "2026-12-16",
      "validUntil": null
    }
  ],
  "page": 0,
  "size": 1,
  "totalElements": 15,
  "totalPages": 15,
  "first": true,
  "last": false
}
```

Para `OVERTIME`, los tres campos de turno son `null` y `amount` es el precio de una hora extra. `id` identifica una versión dentro de su categoría: usar `${kind}:${id}` como clave, porque ambas tablas pueden compartir un mismo número.

Los desempates utilizan `kind` e `id`; turnos nulos se ordenan al final. `totalElements` aplica los mismos filtros que `content`. Una página fuera de rango devuelve 200, `content=[]` y los totales reales; sin coincidencias, los totales son cero. Al cambiar filtros, volver a `page=0`.

```js
const { data } = await http.get('/api/admin/rates/catalog', {
  params: { roomTypeId: 1, kind: 'SHIFT', page: 0, size: 20, sort: 'amount', direction: 'ASC' },
})
const rows = data.content
```

## 6. Vigencia, concurrencia y cotización

Las escrituras son transaccionales. Un cambio de importe comienza **hoy, según UTC**: si la versión anterior comenzó otro día, se cierra ayer y se crea una nueva; si comenzó hoy, se actualiza esa misma versión. Un importe sin cambios no genera otra versión. No hay programación futura desde estos PUT.

Las escrituras del tarifario se serializan mediante bloqueos de BD para evitar versiones duplicadas o configuraciones parcialmente guardadas. Si dos administradores reemplazan el mismo valor, prevalece la última escritura; al guardar, refrescar desde la respuesta. Las lecturas de configuración, páginas y cotizaciones usan una instantánea transaccional coherente.

Los recargos diarios son configuración actual, **no tienen historial de vigencia**. Una cotización nueva consulta las tarifas vigentes para su fecha de entrada y los recargos actuales de BD. No debe usarse para recalcular un cobro histórico cerrado ni sustituye la captura de condiciones comerciales de una estancia.

```http
POST /api/pricing/quote
```

```json
{
  "roomTypeId": 1,
  "stayShiftId": 1,
  "checkIn": "2026-12-17T09:00:00",
  "checkOut": "2026-12-17T12:40:00"
}
```

Con el catálogo demo vigente en esa fecha, el jueves anterior devuelve:

```json
{
  "appliedShiftPrice": 120.00,
  "appliedOvertimeHourlyRate": 40.00,
  "overtimeIntervals": 3,
  "overtimeCharge": 30.00,
  "totalPrice": 150.00,
  "surchargeApplied": false
}
```

El mismo horario en viernes da Q144 de turno, Q48 por hora extra, Q36 de extra y Q180 total. El día de recargo es el **día de entrada**, aunque la estancia cruce medianoche.

Las fechas de cotización son horas locales de negocio sin sufijo `Z` ni offset; no convertirlas silenciosamente a UTC en el navegador. Para turnos de duración, el vencimiento se calcula desde la entrada. Para Noche, la entrada debe estar dentro de 22:00 inclusive y 06:00 exclusiva; termina a las 06:00 correspondientes. Por ejemplo, entrar a las 23:00 no extiende el turno hasta las 07:00. Entrada fuera de esa ventana produce `400 outside_stay_shift_schedule`. El horario se obtiene de BD.

La cotización no registra pagos, consumos ni descuentos. El frontend presenta el desglose calculado por el backend y no debe calcular el total por su cuenta.

## 7. Errores

```json
{ "code": "invalid_request" }
```

| HTTP | `code` | Significado |
|---|---|---|
| 400 | `invalid_request` | Cuerpo, campos, IDs, orden, fecha, filtros o paginado inválidos; configuración incompleta/duplicada |
| 400 | `outside_stay_shift_schedule` | Entrada fuera del horario del turno programado |
| 401 | `unauthorized` | Token ausente, inválido o vencido |
| 403 | `forbidden` | Rol sin permiso |
| 404 | `room_type_not_found` | Tipo consultado/editado inexistente |
| 404 | `pricing_configuration_not_found` | Cotización sin tarifa, hora extra, turno o recargo configurado |
| 409 | `overlapping_rate_period` | Más de una versión vigente para el mismo tipo/turno o tipo/hora extra |

## 8. Comprobación de aceptación y restauración de demo

1. Consultar configuración y contrastar los 15 importes con la tabla de la sección 1.
2. Guardar una copia del cuerpo completo de escritura construido en la sección 3.
3. Cotizar Estándar/3H entre semana, con 40 minutos extra: Q150. Usar una fecha igual o posterior al inicio de vigencia devuelto por la API.
4. Cambiar Estándar/3H a Q125 y hora extra a Q50 mediante el PUT por tipo; repetir una cotización nueva: Q162.50. No requiere reiniciar ni modificar código.
5. Verificar viernes, sábado y domingo: 20 % en turno y hora extra. Para Q125/Q50, con 40 minutos extra el total es Q195.
6. Probar Noche de 22:00 a 06:00, entrada a las 23:00 con salida a las 06:40 y rechazo de una entrada diurna.
7. Intentar GET y PUT administrativos como Gerente, Recepcionista, Camarera y Cocina: todos deben devolver 403.
8. Restaurar con el PUT completo usando la copia original. Confirmar nuevamente los 15 precios y los recargos 0/0/0/0/20/20/20.

Swagger con perfil `local`: `/swagger-ui/index.html`, secciones **Pricing administration** y **Pricing**.
