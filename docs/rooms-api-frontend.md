# Habitaciones: contrato para frontend

Base local: `http://localhost:8080`. Todas las rutas requieren `Authorization: Bearer <token>`; los cuerpos se envían con `Content-Type: application/json`.

**Cambio de contrato:** `GET /api/admin/rooms`, `GET /api/rooms` y `GET /api/branches` devuelven un objeto paginado. Leer `response.data.content`, no `response.data` como arreglo. Los filtros, ordenamiento y paginado se aplican en PostgreSQL. El frontend debe enviar los filtros al servidor y volver a `page=0` cuando cambien. Esta entrega modifica únicamente backend.

## Cómo enviar los parámetros

**Sí se aceptan query params para filtros, paginación y ordenamiento.** Se envían en la URL de las consultas `GET`, después de `?`, separados con `&`. Es la forma usada por esta API; estos GET no reciben un cuerpo JSON.

| Endpoint | Query params aceptados |
|---|---|
| `GET /api/admin/rooms` | `branchId`, `roomTypeId`, `status`, `active`, `q`, `page`, `size`, `sort`, `direction` |
| `GET /api/rooms` | Los mismos; `active=false` no se permite |
| `GET /api/branches` | `q`, `page`, `size`, `sort`, `direction` |
| `GET /api/room-types` | No define filtros ni paginación |
| `GET /api/admin/rooms/{id}` | Sin query params; `id` es un parámetro de ruta |

Con Axios se usa la propiedad **`params`** del segundo argumento. Ejemplo con el cliente `http` que ya envía el token:

```js
const { data } = await http.get('/api/admin/rooms', {
  params: {
    branchId: 1,
    roomTypeId: 2,
    status: 'AVAILABLE',
    active: true,
    q: '101',
    page: 0,
    size: 20,
    sort: 'number',
    direction: 'ASC',
  },
})

const rooms = data.content
const total = data.totalElements
```

Esto genera una URL como:

```http
GET /api/admin/rooms?branchId=1&roomTypeId=2&status=AVAILABLE&active=true&q=101&page=0&size=20&sort=number&direction=ASC
```

Para sucursales:

```js
const { data } = await http.get('/api/branches', {
  params: { q: 'Central', page: 0, size: 20, sort: 'name', direction: 'ASC' },
})
const branches = data.content
```

Enviar solo los filtros que se quieran aplicar, cada uno con un único valor; omitir los demás en lugar de enviar textos como `"null"`, `"undefined"` o `"ALL"`. En administración, omitir `active` incluye activas e inactivas; `active: false` filtra solo las inactivas. No eliminar valores válidos como `false` o `page: 0` al construir los parámetros. Axios se encarga de codificar la URL.

Los `POST`, `PUT` y `PATCH` de escritura reciben sus datos en el **cuerpo JSON** documentado en la sección 3, no como filtros en `params`. Por ejemplo: `http.patch('/api/admin/rooms/8/active', { active: false })`.

## 1. Catálogos para los selectores

Disponibles para Administrador, Gerente y Recepcionista. Las sucursales pueden crecer y se paginan; tipos de habitación es un catálogo pequeño que se entrega completo.

```http
GET /api/branches?q=Central&page=0&size=20&sort=name&direction=ASC
```
```json
{
  "content": [{ "id": 1, "name": "Sucursal Central" }],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

Recepción solo puede recibir su sucursal; administración y gerencia pueden consultar todas mediante páginas. El conteo también respeta ese permiso.

Parámetros de sucursales: `q` busca una parte literal del nombre, sin distinguir mayúsculas (máximo 100 caracteres); `page=0`, `size=20` (1–100), `sort=name` (`id` o `name`) y `direction=ASC` (`ASC` o `DESC`). Se agregan los IDs como desempate. Una búsqueda sin resultados o una página fuera de rango devuelve `content=[]`, manteniendo los totales correspondientes. Para un selector con muchas sucursales, usar búsqueda remota/paginación, no asumir que la primera página contiene todas.

Tipos de habitación conserva la respuesta de tipo arreglo, sin paginación:

```http
GET /api/room-types
```
```json
[
  { "id": 1, "name": "Estándar", "description": "Cama matrimonial y garaje privado" },
  { "id": 2, "name": "Jacuzzi", "description": "Estándar más jacuzzi" },
  { "id": 3, "name": "Suite", "description": "Jacuzzi más sala y pasaplatos ampliado" }
]
```

Los IDs son ejemplos: usar siempre los que devuelve la API.

## 2. Listados paginados

| Ruta | Permisos | Registros |
|---|---|---|
| `GET /api/admin/rooms` | Administrador | Activas e inactivas, salvo filtro `active` |
| `GET /api/rooms` | Administrador, Gerente, Recepcionista | Solo activas, para tablero |

Ambas rutas aceptan estos query parameters (sin cuerpo JSON):

| Parámetro | Valores / significado | Predeterminado |
|---|---|---|
| `branchId` | Entero positivo, sucursal exacta | Sucursal del usuario |
| `roomTypeId` | Entero positivo, tipo exacto | Todos los tipos |
| `status` | `AVAILABLE`, `RESERVED`, `OCCUPIED`, `CLEANING`, `MAINTENANCE` | Todos los estados |
| `active` | Administración: `true` / `false` / omitido. Tablero: solo `true` u omitido | Administración: ambas; tablero: activas |
| `q` | Contiene texto en número **o** garaje, sin distinguir mayúsculas; máximo 10 letras ASCII, números o guiones | Sin búsqueda |
| `page` | Entero desde `0` | `0` |
| `size` | Entero entre `1` y `100` | `20` |
| `sort` | `id`, `number`, `garageNumber`, `roomTypeId`, `status`, `statusSince` | `number` |
| `direction` | `ASC` o `DESC` | `ASC` |

- Los filtros se combinan con **AND**; solo la búsqueda `q` usa número **OR** garaje. `q` vacío/en blanco se ignora.
- Recepción no puede consultar otra sucursal (403). Gerencia y administración sí. Si el usuario no tiene sucursal, debe enviar `branchId`.
- Una sucursal inexistente devuelve 404. Un tipo positivo sin coincidencias devuelve una página vacía.
- Solo se permite un campo de ordenamiento. Empates se resuelven por `id` en la misma dirección. Números/garajes se ordenan como texto: `"10"` puede ir antes de `"2"`.
- La paginación usa offset. Entre solicitudes distintas, altas/bajas/cambios pueden mover registros; al refrescar conviene recargar la página. Los totales corresponden a **todos los filtros**, no solo al contenido de la página.

Ejemplo:

```http
GET /api/admin/rooms?branchId=1&roomTypeId=1&status=AVAILABLE&active=true&q=101&page=0&size=20&sort=number&direction=ASC
```

Respuesta **200**:

```json
{
  "content": [
    {
      "id": 8,
      "branchId": 1,
      "roomTypeId": 1,
      "roomType": "Estándar",
      "number": "101",
      "garageNumber": "G101",
      "status": "AVAILABLE",
      "statusSince": "2026-12-14T12:00:00Z",
      "active": true,
      "maintenanceNote": null
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

`size` es el tamaño solicitado, no la cantidad recibida. Sin coincidencias: `content=[]`, `totalElements=0`, `totalPages=0`. Una página fuera de rango devuelve 200 y `content=[]`, conservando los totales reales. `first` indica `page=0`; `last` es verdadero al llegar o superar la última página.

El tablero devuelve **el mismo objeto de paginación**, pero sus elementos tienen esta forma:

```json
{
  "id": 8,
  "branchId": 1,
  "number": "101",
  "garageNumber": "G101",
  "roomType": "Estándar",
  "status": "AVAILABLE",
  "statusSince": "2026-12-14T12:00:00Z",
  "maintenanceNote": null,
  "stay": null,
  "reservation": null,
  "housekeeper": null
}
```

El ejemplo corresponde a una habitación libre sin relaciones operativas. Ahora `stay` contiene la estancia activa con `scheduledEndAt`, `remainingSeconds`, `overdueSeconds` y `alert`; `reservation` incluye la reserva pendiente, y `housekeeper`/`cleaning` incluyen la asignación de limpieza abierta, cuando existan. La página también devuelve `branchId`, `serverTime` y `shiftAlertMinutes`. No se devuelven placas ni códigos de clientes.

Recepción y gerencia pueden suscribirse a `GET /api/rooms/events?branchId=1`, autenticado con Bearer. En `board-ready` y `board-changed`, volver a consultar la página con sus filtros; el canal no sustituye al listado ni envía un mensaje por segundo para cada contador. Usar streaming `fetch` o un cliente SSE que permita cabeceras, porque `EventSource` nativo no permite añadir Authorization. El contrato completo, reconexión, tipos de datos y permisos están en [Real-Time Room Board](realtime-room-board.md). El acceso del administrador al listado se conserva; el canal SSE corresponde a recepción y gerencia.

`totalElements` es el total del filtro actual: no usarlo como conteo global de todos los estados. Para recorrer resultados, solicitar páginas hasta `last=true`; evitar cargar todo para luego filtrar en el navegador.

## 3. Consulta y escritura (solo Administrador)

| Método y ruta | JSON de entrada | Respuesta |
|---|---|---|
| `GET /api/admin/rooms/{id}` | Sin cuerpo | 200, objeto habitación de administración, sin envoltorio paginado |
| `POST /api/admin/rooms` | `{"branchId":1,"roomTypeId":1,"number":"101","garageNumber":"G101"}` | 201, habitación creada Libre + cabecera `Location` |
| `PUT /api/admin/rooms/{id}` | `{"roomTypeId":2,"number":"101","garageNumber":"G101"}` | 200, habitación actualizada |
| `PATCH /api/admin/rooms/{id}/active` | `{"active":false}` o `{"active":true}` | 200, habitación actualizada |
| `DELETE /api/admin/rooms/{id}` | Sin cuerpo | 204, sin JSON; baja lógica |
| `POST /api/admin/rooms/{id}/maintenance` | `{"note":"Jacuzzi sin presión"}` | 200, habitación en `MAINTENANCE` |
| `DELETE /api/admin/rooms/{id}/maintenance` | Sin cuerpo | 200, reparación confirmada; `AVAILABLE` si terminó la limpieza, o `MAINTENANCE` si hay tarea pendiente |

Las respuestas con habitación usan el objeto mostrado dentro de `content` en administración. Todos los campos del POST/PUT son obligatorios; PUT no cambia sucursal ni estado. Número y garaje admiten de 1 a 10 letras ASCII, números o guiones y son únicos por sucursal, distinguiendo mayúsculas. La nota admite de 1 a 200 caracteres y no puede estar en blanco.

Ocupadas/reservadas no se editan; ocupadas/reservadas/en limpieza no se desactivan. Solo una habitación activa y Libre entra en mantenimiento. La baja conserva datos e identificadores: para recuperarla, enviar `active=true`.

El cierre de mantenimiento conserva el historial y resuelve los reportes de falla vinculados; no borra registros ni omite la confirmación de limpieza de RN-03. Usar el estado efectivamente devuelto por el servidor. El flujo y las rutas de camarera/gerencia están en [Cleaning and Maintenance](housekeeping.md).

## 4. Errores

```json
{ "code": "invalid_request" }
```

| HTTP | `code` |
|---|---|
| 400 | `invalid_request` (incluye filtros, página, tamaño y orden inválidos), `invalid_room_type` (escritura) |
| 401 | `unauthorized` |
| 403 | `forbidden` |
| 404 | `room_not_found`, `branch_not_found` |
| 409 | `room_number_taken`, `garage_number_taken`, `room_in_use`, `room_not_available`, `room_not_in_maintenance` |

Swagger completo: `/swagger-ui/index.html` con perfil `local`. Colección lista para importar: `docs/postman/AutoStay.postman_collection.json`.
