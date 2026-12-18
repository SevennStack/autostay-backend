# Usuarios: contrato para frontend

Base local: `http://localhost:8080`. **Todas estas rutas requieren rol Administrador** y la cabecera `Authorization: Bearer <token>`. Los cambios reciben `Content-Type: application/json`. Swagger está disponible en `/swagger-ui/index.html` con el perfil `local`, bajo **User administration**.

## Endpoints

| Método | Ruta | Resultado |
|---|---|---|
| GET | `/api/admin/users` | 200, listado paginado y filtrado |
| GET | `/api/admin/users/{id}` | 200, un usuario; sin filtros ni paginación |
| POST | `/api/admin/users` | 201, usuario creado y cabecera `Location` |
| PUT | `/api/admin/users/{id}` | 200, usuario actualizado |
| PATCH | `/api/admin/users/{id}/active` | 200, usuario activado/desactivado |
| DELETE | `/api/admin/users/{id}` | 204, baja lógica, sin cuerpo de respuesta |

## Listado: query params

Los filtros se envían como **query params** en el GET, no como JSON. Todos son opcionales y se combinan con **AND**; únicamente `q` busca nombre **OR** username.

| Param | Acepta | Predeterminado |
|---|---|---|
| `q` | Parte literal del nombre completo o username, sin distinguir mayúsculas; máximo 150 caracteres; blanco se ignora | Sin búsqueda |
| `username` | Username exacto, distinguiendo mayúsculas; 4–20 letras ASCII o números | Todos |
| `role` | `Administrador`, `Gerente`, `Recepcionista`, `Camarera`, `Cocina` | Todos |
| `branchId` | Entero positivo; sucursal exacta | Todas, incluidas cuentas sin sucursal |
| `staffShiftId` | Entero positivo; turno de personal exacto | Todos, incluidas cuentas sin turno |
| `active` | `true` o `false` | Activos e inactivos |
| `page` | Entero desde `0` | `0` |
| `size` | Entre `1` y `100` | `20` |
| `sort` | `id`, `fullName`, `username`, `role`, `branchId`, `staffShiftId`, `active`, `createdAt` | `username` |
| `direction` | `ASC` o `DESC` | `ASC` |

```http
GET /api/admin/users?q=ana&role=Recepcionista&branchId=1&active=true&page=0&size=20&sort=fullName&direction=ASC
```

Ejemplo con el cliente Axios que ya envía el token:

```js
const { data } = await http.get('/api/admin/users', {
  params: {
    q: 'ana',
    role: 'Recepcionista',
    branchId: 1,
    active: true,
    page: 0,
    size: 20,
    sort: 'fullName',
    direction: 'ASC',
  },
})

const users = data.content
const total = data.totalElements
```

Respuesta **200**:

```json
{
  "content": [
    {
      "id": 8,
      "fullName": "Ana López",
      "username": "analopez",
      "role": "Recepcionista",
      "branchId": 1,
      "staffShiftId": 1,
      "active": true,
      "createdAt": "2026-12-14T12:00:00Z"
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

- Filtros y paginación se aplican en PostgreSQL. Los totales corresponden al filtro completo, no a la página recibida.
- Empates de orden se resuelven por `id` en la misma dirección; valores nulos van al final.
- Sin coincidencias: `content=[]`, `totalElements=0`, `totalPages=0`. Una página fuera de rango devuelve 200 y contenido vacío, conservando los totales reales.
- Un filtro por sucursal/username sin coincidencias devuelve una página vacía, no 404. El 404 de sucursal corresponde a creación/edición con una referencia inexistente.
- Volver a `page=0` al cambiar filtros. Omitir filtros que no se usen; no enviar `"ALL"`, `"null"` ni `"undefined"`. Conservar `active: false` y `page: 0` al construir `params`.

## Consulta por ID

```http
GET /api/admin/users/8
```

Devuelve directamente el objeto usuario mostrado dentro de `content`, sin envoltorio paginado. `{id}` es un parámetro de ruta, no un filtro.

## Crear

```http
POST /api/admin/users
```

```json
{
  "fullName": "Ana López",
  "username": "analopez",
  "password": "ClaveDemo123",
  "role": "Recepcionista",
  "branchId": 1,
  "staffShiftId": 1
}
```

Devuelve **201** y el usuario creado con `active=true`; `Location` apunta a su consulta por ID.

- `fullName`: obligatorio, no vacío, máximo 150 caracteres; se recortan espacios exteriores.
- `username`: obligatorio, único incluso entre cuentas inactivas, distingue mayúsculas; de 4 a 20 letras ASCII o números.
- `password`: obligatorio, mínimo 8 caracteres, no puede estar en blanco y máximo **72 bytes UTF-8**. Caracteres con tilde pueden ocupar más de un byte. El servidor guarda BCrypt y nunca devuelve la contraseña ni el hash.
- `role`: obligatorio y escrito exactamente como en la tabla de filtros; no enviar `ADMINISTRATOR` ni otros códigos internos.
- `branchId`: opcional, admite `null`; cuando se envía debe identificar una sucursal existente. Para asignar acceso operativo por sucursal, seleccionar la correspondiente. Obtener opciones desde el listado paginado `GET /api/branches`.
- `staffShiftId`: opcional, admite `null`; cuando se envía debe identificar un turno de personal existente y el rol debe ser `Recepcionista`, `Camarera` o `Cocina` (con `Administrador` o `Gerente` devuelve 400). Obtener opciones desde `GET /api/admin/staff-shifts` (ver `staff-shifts-api-frontend.md`).

## Editar

```http
PUT /api/admin/users/8
```

```json
{
  "fullName": "Ana María López",
  "username": "analopez",
  "role": "Recepcionista",
  "branchId": 2,
  "staffShiftId": 3
}
```

Devuelve **200** y el usuario actualizado. `fullName`, `username` y `role` son obligatorios. `branchId` omitido o `null` **quita la sucursal**; para conservarla, enviar el ID actual. Lo mismo con `staffShiftId`: omitido o `null` **quita el turno**.

Para reemplazar la contraseña, incluir también `"password": "NuevaClave123"`. Si se omite o se envía `null`, se conserva la actual; no enviar una cadena vacía. Reemplazarla limpia los intentos fallidos y el bloqueo temporal de acceso.

Cambiar username, contraseña, rol o sucursal **revoca todas las sesiones del usuario afectado**. Cambiar solamente el nombre o el turno no las revoca. Si el administrador modifica su propio username/contraseña/sucursal, la operación devuelve 200, pero debe iniciar sesión nuevamente para las peticiones siguientes. No puede cambiar su propio rol.

## Activar, desactivar y eliminar

```http
PATCH /api/admin/users/8/active
```

```json
{ "active": false }
```

Devuelve **200** y el usuario actualizado. Usar `true` para reactivarlo. Reactivar no elimina un bloqueo temporal por intentos fallidos; una sustitución de contraseña sí lo limpia.

```http
DELETE /api/admin/users/8
```

Sin cuerpo JSON; devuelve **204** y equivale a desactivar. La cuenta y su historial se conservan, el username sigue reservado y sus sesiones se revocan. Repetir la baja es idempotente. Tras reactivar se necesita un nuevo login: los tokens anteriores no vuelven a funcionar. El administrador no puede desactivarse a sí mismo.

## Errores

Formato uniforme:

```json
{ "code": "username_taken" }
```

| HTTP | `code` | Significado |
|---|---|---|
| 400 | `invalid_request` | JSON, campos, filtros, página, tamaño u orden inválidos |
| 401 | `unauthorized` | Token ausente, vencido, revocado o cuenta no disponible |
| 403 | `forbidden` | El rol no es Administrador |
| 404 | `user_not_found` | ID de usuario inexistente |
| 404 | `branch_not_found` | Sucursal inexistente en creación/edición |
| 404 | `staff_shift_not_found` | Turno de personal inexistente en creación/edición |
| 409 | `username_taken` | Username ya utilizado |
| 409 | `cannot_deactivate_self` | Intento de desactivar/eliminar la propia cuenta |
| 409 | `cannot_change_own_role` | Intento de cambiar el propio rol |

Las respuestas de perfiles y listados no incluyen contraseñas, hashes, tokens, contadores de intentos ni campos de bloqueo.
