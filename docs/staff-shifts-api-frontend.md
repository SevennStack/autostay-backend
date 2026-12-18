# Turnos del personal: contrato para frontend

Base local: `http://localhost:8080`. **Estas rutas requieren rol Administrador** y la cabecera `Authorization: Bearer <token>`. Swagger: **Staff shift administration**.

Son los tres turnos de trabajo del personal (`staff_shift`): mañana, tarde y noche, cada uno con su cierre de caja. No confundir con los turnos de estancia del cliente (`stay_shift`: 3 h, 6 h, 12 h, noche). Recepción y gerencia siguen usando `GET /api/staff-shifts` al abrir caja.

## Endpoints

| Método | Ruta | Resultado |
|---|---|---|
| GET | `/api/admin/staff-shifts` | 200, los turnos ordenados por hora de inicio |
| PUT | `/api/admin/staff-shifts/{id}` | 200, cambia el horario de un turno y devuelve todos |

## Listado

```json
[
  { "id": 1, "name": "MORNING", "startTime": "06:00:00", "endTime": "14:00:00", "assignedStaff": 6 },
  { "id": 2, "name": "AFTERNOON", "startTime": "14:00:00", "endTime": "22:00:00", "assignedStaff": 6 },
  { "id": 3, "name": "NIGHT", "startTime": "22:00:00", "endTime": "06:00:00", "assignedStaff": 3 }
]
```

- `name` es un código fijo: `MORNING` (Mañana), `AFTERNOON` (Tarde), `NIGHT` (Noche). No se crean ni se eliminan turnos.
- `endTime` menor que `startTime` significa que el turno termina al día siguiente.
- `assignedStaff` cuenta los usuarios **activos** con ese turno (`staffShiftId` en `/api/admin/users`).

## Cambiar el horario

```http
PUT /api/admin/staff-shifts/1
```

```json
{ "startTime": "07:00", "endTime": "15:00" }
```

- Horas en minutos exactos (`HH:mm` o `HH:mm:00`); ambas obligatorias.
- Inicio y fin iguales devuelve 400.
- El nuevo horario no puede cruzarse con otro turno (409 `staff_shift_overlap`). Para mover dos turnos que se tocan, acortar primero uno y luego extender el otro.
- El cambio queda en la bitácora (`audit_log`, tabla `staff_shift`).
- Las cajas ya abiertas o cerradas conservan su turno, pero muestran el horario nuevo.

## Errores

| HTTP | `code` | Significado |
|---|---|---|
| 400 | `invalid_request` | JSON u horas inválidas, segundos distintos de cero o inicio igual al fin |
| 401 | `unauthorized` | Token ausente, vencido o revocado |
| 403 | `forbidden` | El rol no es Administrador |
| 404 | `staff_shift_not_found` | ID de turno inexistente |
| 409 | `staff_shift_overlap` | El horario se cruza con otro turno |
