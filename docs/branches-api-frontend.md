# Sucursales: contrato para frontend

Base local: `http://localhost:8080`. Todas las rutas requieren `Authorization: Bearer <token>`. Los cuerpos JSON usan `Content-Type: application/json`.

Esta entrega implementa la gestión únicamente en backend. El CRUD administrativo requiere rol **Administrador**.

## 1. Endpoints

| Método y ruta | Entrada | Respuesta |
|---|---|---|
| `GET /api/admin/branches` | Query params de listado | 200, objeto paginado |
| `GET /api/admin/branches/{id}` | ID positivo en ruta | 200, objeto sucursal |
| `POST /api/admin/branches` | JSON con `name`, `address`, `phone` | 201, sucursal creada y cabecera `Location` |
| `PUT /api/admin/branches/{id}` | ID positivo y JSON con los tres campos | 200, sucursal actualizada |
| `DELETE /api/admin/branches/{id}` | ID positivo en ruta, sin cuerpo | 204, sin JSON |

**Filtros, ordenamiento y paginado se definen únicamente para el listado (`findAll`).** La consulta individual y las escrituras no utilizan esos parámetros ni devuelven envoltorio paginado.

## 2. Listado paginado

```http
GET /api/admin/branches?q=norte&page=0&size=20&sort=name&direction=ASC
```

| Parámetro | Significado | Predeterminado |
|---|---|---|
| `q` | Parte literal del nombre, sin distinguir mayúsculas; máximo 100 caracteres | Sin búsqueda |
| `page` | Entero desde 0 | `0` |
| `size` | Entero entre 1 y 100 | `20` |
| `sort` | `id` o `name` | `name` |
| `direction` | `ASC` o `DESC` | `ASC` |

El texto vacío/en blanco se ignora. `%` y `_` se buscan como caracteres literales. Se usa el ID como desempate en la misma dirección del orden solicitado. Filtros, orden y paginado se ejecutan en PostgreSQL; los totales corresponden a la búsqueda completa.

Respuesta **200**:

```json
{
  "content": [
    {
      "id": 2,
      "name": "Sucursal Norte",
      "address": "Zona 2, Quetzaltenango",
      "phone": "77000001"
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

Leer `data.content` como arreglo. `size` es el tamaño solicitado. Sin coincidencias, `content=[]`, `totalElements=0`, `totalPages=0`. Una página fuera de rango devuelve 200 con contenido vacío y los totales reales. Al cambiar la búsqueda, volver a `page=0`.

Ejemplo con un cliente Axios que ya incluye el token:

```js
const { data } = await http.get('/api/admin/branches', {
  params: { q: 'norte', page: 0, size: 20, sort: 'name', direction: 'ASC' },
})
const branches = data.content
const total = data.totalElements
```

Omitir parámetros sin valor; no enviar textos como `"null"`, `"undefined"` o `"ALL"`.

## 3. Crear, consultar y editar

POST y PUT reciben el mismo cuerpo; todos sus campos son obligatorios:

```json
{
  "name": "Sucursal Norte",
  "address": "Zona 2, Quetzaltenango",
  "phone": "77000001"
}
```

| Campo | Validación |
|---|---|
| `name` | No vacío/en blanco, máximo 100 caracteres; único, distingue mayúsculas |
| `address` | No vacío/en blanco, máximo 200 caracteres |
| `phone` | Texto no vacío/en blanco, máximo 20 caracteres |

Se eliminan espacios de los extremos al guardar. El teléfono es texto para conservar prefijos, separadores y ceros iniciales. PUT reemplaza los tres campos y conserva el ID y las relaciones de la sucursal.

GET por ID, POST y PUT devuelven directamente el objeto sucursal mostrado dentro de `content`, sin metadatos de paginación.

```js
const { data: created } = await http.post('/api/admin/branches', {
  name: 'Sucursal Norte', address: 'Zona 2, Quetzaltenango', phone: '77000001',
})
const { data: branch } = await http.get(`/api/admin/branches/${created.id}`)
await http.put(`/api/admin/branches/${branch.id}`, {
  name: 'Sucursal Norte', address: 'Nueva dirección', phone: '77000002',
})
```

## 4. Eliminar

```js
await http.delete(`/api/admin/branches/${id}`)
```

La eliminación es física y solo se permite cuando no existen registros asociados. Usuarios, habitaciones (incluso inactivas) u otros registros relacionados impiden eliminar y producen **409 `branch_in_use`**. No se borran ni reasignan registros relacionados. No hay un campo `active` ni una operación de restauración para sucursales.

Tras un 204, recargar el listado; si la página quedó vacía, retroceder una página cuando corresponda. No intentar leer JSON del DELETE.

## 5. Selector de sucursales

`GET /api/branches` sigue siendo el listado básico paginado para Administrador, Gerente y Recepcionista. Acepta los mismos parámetros de listado, pero sus elementos contienen únicamente `id` y `name`.

Recepción recibe solo su sucursal; administración y gerencia pueden consultar todas. Para la pantalla de gestión usar `/api/admin/branches`, que incluye dirección y teléfono. Para selectores grandes usar búsqueda remota/paginación.

## 6. Errores

```json
{ "code": "branch_in_use" }
```

| HTTP | `code` | Significado |
|---|---|---|
| 400 | `invalid_request` | Cuerpo, ID, filtro, página, tamaño u orden inválido |
| 401 | `unauthorized` | Token ausente, inválido o vencido |
| 403 | `forbidden` | Sin permiso de administrador para el CRUD |
| 404 | `branch_not_found` | La sucursal no existe |
| 409 | `branch_name_taken` | El nombre ya está registrado |
| 409 | `branch_in_use` | Existen registros asociados; no se puede eliminar |

Swagger con perfil `local`: `/swagger-ui/index.html`, sección **Branch administration**.
