# Configuración del sistema: contrato para frontend

Base local: `http://localhost:8080`. Todas las rutas requieren `Authorization: Bearer <token>` y solo las puede usar el **Administrador** (cualquier otro rol recibe `403 forbidden`; sin token, `401`). Ninguna respuesta se guarda en caché (`Cache-Control: no-store`) y los cuerpos se envían con `Content-Type: application/json`.

## Reglas del sistema y reglas propias

La configuración son **reglas**: cada fila de `system_configuration` con nombre, grupo, unidad, rango y descripción. La pantalla se dibuja solo con lo que devuelve la API.

- **Reglas del sistema** (`system: true`): las siete que el sistema lee por su clave en cotización, check-out, reservas y tablero. Se puede cambiar su valor, su nombre y su descripción, pero **no se desactivan** y su grupo, unidad y rango son fijos. Si faltaran, esos flujos fallarían.
- **Reglas propias** (`system: false`): las crea el Administrador. Se guardan, se listan y se pueden editar y desactivar, pero **ningún cálculo del sistema las lee** hasta que se programe su uso. No se borran: se desactivan y pueden reactivarse.

| Clave del sistema | Mínimo | Máximo | Referencia |
|---|---|---|---|
| `pricing_grace_period_minutes` | 1 | 60 | RN-02 |
| `pricing_overtime_interval_minutes` | 1 | 60 | RN-02 |
| `reservation_deposit_percentage` | 0 | 100 | RN-04 |
| `reservation_no_show_grace_period_minutes` | 1 | 240 | RN-04 |
| `monthly_visit_discount_min_visits` | 1 | 100 | RN-07 |
| `monthly_visit_discount_percentage` | 0 | 100 | RN-07 |
| `shift_alert_minutes` | 1 | 120 | Módulo 3 |

La tolerancia no acepta 0 porque la cotización y el check-out la leen como un entero positivo.

## `GET /api/admin/settings`

Todas las reglas, activas e inactivas, en el orden de la pantalla (las propias al final, en el orden en que se crearon).

```json
[
  {
    "key": "pricing_grace_period_minutes",
    "value": 10,
    "description": "Minutos después del fin del turno en los que todavía no se cobra tiempo extra.",
    "name": "Tolerancia al vencer el turno",
    "group": "Tiempo extra",
    "unit": "min",
    "min": 1,
    "max": 60,
    "reference": "RN-02",
    "active": true,
    "system": true
  }
]
```

| Campo | Tipo | Notas |
|---|---|---|
| `key` | texto | Identificador estable en inglés; no se traduce ni se cambia. |
| `value` | número entero | Siempre dentro de `min` y `max`. |
| `description` | texto o `null` | Texto de ayuda **en español**, tal como se guarda en la base. |
| `name`, `group`, `unit` | texto | Nombre visible, sección de la pantalla y unidad (`min`, `%`, `visita`…), en español. |
| `min`, `max` | enteros | Rango que acepta el valor. |
| `reference` | texto o `null` | Regla de negocio de origen (`RN-02`…); solo la tienen las reglas sembradas. |
| `active` | booleano | `false` si la regla está desactivada. |
| `system` | booleano | `true` en las siete reglas que lee el sistema. |

## `PUT /api/admin/settings` (guardar valores)

Se envían **solo las claves que cambian**, como números, y solo reglas activas:

```json
{ "pricing_grace_period_minutes": 12, "reservation_deposit_percentage": 40 }
```

Responde `200` con la lista completa actualizada. Todo se valida antes de guardar y se guarda en una sola transacción: si un valor es inválido no se guarda ninguno. El rango es el `min` y `max` de cada regla.

| Código | Cuándo |
|---|---|
| `400 invalid_setting_value` | Un valor `null`, no entero (`10.5`) o fuera del rango de su regla. `10.0` se acepta como `10`. |
| `400 unknown_setting` | La clave no existe o la regla está desactivada. |
| `400 invalid_request` | Cuerpo ausente, vacío (`{}`), que no es un objeto JSON, o con un valor que no es número (`"abc"`, `true`, un arreglo). |

## `POST /api/admin/settings` (crear una regla propia)

```json
{ "key": "salida_tardia_minutos", "name": "Salida tardía", "description": "Minutos sin cobro.",
  "group": "Tiempo extra", "unit": "min", "min": 0, "max": 60, "value": 15 }
```

Responde `201` con la regla creada y el encabezado `Location: /api/admin/settings/salida_tardia_minutos`. La regla queda activa, al final de la lista.

- `key`: minúsculas, números y guion bajo, empieza con letra, de 3 a 100 caracteres. No se puede cambiar después.
- `name` (hasta 100), `group` (hasta 60) y `unit` (hasta 20) son obligatorios. `description` es opcional (hasta 255; vacía se guarda como `null`).
- `min` y `max`: enteros de 0 a 1 000 000, con `min` menor o igual que `max`. `value`: entero entre ambos.

| Código | Cuándo |
|---|---|
| `400 invalid_request` | Falta un campo, la clave está mal formada, un texto está vacío o es demasiado largo, o el cuerpo está mal formado. |
| `400 invalid_setting_range` | `min` o `max` no son enteros, salen de 0 a 1 000 000, o `min` es mayor que `max`. |
| `400 invalid_setting_value` | `value` no es entero o queda fuera de `min` y `max`. |
| `409 setting_already_exists` | La clave ya existe, incluidas las siete del sistema y las reglas desactivadas. |

## `PUT /api/admin/settings/{key}` (editar una regla)

Reemplaza `name`, `description`, `group`, `unit`, `min` y `max` (mismos campos y validaciones que al crear, sin `key` ni `value`). **El valor no cambia**; se guarda con el `PUT` de valores. Responde `200` con la regla.

| Código | Cuándo |
|---|---|
| `400 invalid_request` / `400 invalid_setting_range` | Igual que al crear. |
| `400 invalid_setting_value` | El valor actual quedaría fuera del nuevo rango. |
| `404 setting_not_found` | La clave no existe. |
| `409 setting_protected` | En una regla del sistema se envió un `group`, `unit`, `min` o `max` distinto del guardado. Solo `name` y `description` pueden cambiar. |

## `PATCH /api/admin/settings/{key}/active` (desactivar y reactivar)

```json
{ "active": false }
```

Responde `200` con la regla. Una regla desactivada sigue en la lista (con `active: false`) y no acepta valores hasta reactivarla.

| Código | Cuándo |
|---|---|
| `400 invalid_request` | Falta `active` o no es un booleano. |
| `404 setting_not_found` | La clave no existe. |
| `409 setting_protected` | Se intentó desactivar una regla del sistema. |

## Auditoría y efecto en el sistema

Cada alta, edición, cambio de valor y desactivación queda en `audit_log` (trigger de la migración V26) con el usuario que lo hizo y los valores anterior y nuevo. Guardar el mismo valor no deja registro. Los valores de las reglas del sistema se usan desde el momento en que se guardan: no hay caché.

## Idioma de los textos

Igual que los demás textos visibles que vienen de la base (`role.name`, `payment_method.name`, `stay_shift.name`), `name`, `group`, `unit` y `description` se guardan directamente en español. La API no negocia idioma (`Accept-Language` no tiene efecto) y los códigos, claves y nombres de campo se mantienen en inglés. Para cambiar uno de esos textos basta un `UPDATE` sobre `system_configuration` (no edites la migración V26: Flyway rechaza una migración ya aplicada cuyo contenido cambió). Si se deja la descripción vacía o en blanco, la API devuelve `null`.

## Errores generales

| Código HTTP | Cuándo |
|---|---|
| `401` | Sin token o token vencido. |
| `403` | El usuario no es Administrador. |
| `500` | Falta una de las siete reglas del sistema o su valor guardado no es válido (`InvalidSystemConfigurationException`). La descripción y los demás textos nunca provocan este error. |
