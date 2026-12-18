# Rooms — HU-01-02

> Historical room-module handoff, preserved for the documentation team. The updated baseline also includes rates, check-in, billing and migrations through V19; this feature adds inventory V20. See [Backend module assessment](backend-module-assessment.md) and [Inventory verification status](inventory.md#verification-status-on-december-17-2026) for the current scope and known local-suite compatibility issues. References below to migrations through V9 describe the original room delivery, not the complete current application.

## Running the flow

Start the backend with the `local` profile (see the root README). Flyway applies migrations through V9 on startup. Frontend configuration uses `VITE_USE_MOCKS=false` and `VITE_API_URL=http://localhost:8080`. Room and branch list endpoints return paginated objects; frontend must adopt the [frontend API handoff](rooms-api-frontend.md) before consuming this version. This backend update does not modify frontend.

Log in as the demo administrator (`admin` / `admin1234`), open **Sucursales y habitaciones**, select a branch and create a room. Its type and private garage are required. Selecting a card consults the persisted room before opening its details. The room starts in `AVAILABLE` and appears on the selected branch's board for reception and management.

Swagger UI: `http://localhost:8080/swagger-ui/index.html` (local profile). Authenticate using the token returned by `POST /api/auth/login`.

## API

Every route requires a bearer token. Administrators alone may use `/api/admin/rooms/**`.

| Method | Route | Result |
|---|---|---|
| GET | `/api/branches` | Paginated accessible branches; reception sees its own branch only |
| GET | `/api/room-types` | Catalog names and features |
| GET | `/api/rooms?branchId=1` | Paginated active rooms and current operational states |
| GET | `/api/admin/rooms?branchId=1` | Paginated branch rooms including inactive rooms |
| GET | `/api/admin/rooms/{id}` | One room with branch, type and private garage association |
| POST | `/api/admin/rooms` | Create; 201 with Location and room body |
| PUT | `/api/admin/rooms/{id}` | Update type, room number and garage; 200 |
| DELETE | `/api/admin/rooms/{id}` | Logical deletion; 204 |
| PATCH | `/api/admin/rooms/{id}/active` | Activate/deactivate; 200 |
| POST | `/api/admin/rooms/{id}/maintenance` | Start maintenance with a required note; 200 |
| DELETE | `/api/admin/rooms/{id}/maintenance` | End maintenance; 200 |

Create body:

```json
{ "branchId": 1, "roomTypeId": 1, "number": "101", "garageNumber": "G101" }
```

PUT uses the same body without `branchId`. PATCH accepts `{ "active": false }`. Maintenance accepts `{ "note": "Jacuzzi sin presión" }` (1–200 characters, not blank).

Room and garage codes accept 1–10 ASCII letters, digits or hyphens. The DBA's constraints preserve **case-sensitive uniqueness per branch**, including inactive rooms. Logical deletion does not release identifiers or delete history; reactivate the same record instead. Branch transfer and arbitrary status edits are not catalog operations.

Errors use `{ "code": "..." }`:

| HTTP | Codes |
|---|---|
| 400 | `invalid_request`, `invalid_room_type` |
| 401 | `unauthorized` |
| 403 | `forbidden` |
| 404 | `room_not_found`, `branch_not_found` |
| 409 | `room_number_taken`, `garage_number_taken`, `room_in_use`, `room_not_available`, `room_not_in_maintenance` |

## Operational rules and integration

- Room lists use server-side filters, allowlisted sorting and SQL `LIMIT/OFFSET`. Defaults: page 0, size 20 (maximum 100), number ASC. Responses contain `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, `last`. See the [frontend handoff](rooms-api-frontend.md) for all query parameters and JSON examples.
- Counts and content are read in one read-only REPEATABLE READ transaction so both use the same database snapshot. Stable sorting appends id to break ties. Separate HTTP requests can still observe changes to the data.

- Exactly one of `AVAILABLE`, `RESERVED`, `OCCUPIED`, `CLEANING`, `MAINTENANCE` is stored. Inactive is a separate catalog flag, not a sixth state.
- Receptionists read only their assigned branch. Managers and administrators may select another branch. If `branchId` is omitted, the actor's branch is used; actors without a branch must supply one.
- Occupied/reserved rooms cannot be edited. Occupied/reserved/cleaning rooms cannot be deactivated. This also prevents dropping an ongoing cleaning task from the board.
- Only an **active AVAILABLE** room can start maintenance or accept direct assignment. Ending maintenance requires an active MAINTENANCE room.
- Repair confirmation now resolves linked fault reports through housekeeping. It returns AVAILABLE only when cleaning is finished; with an open cleaning task the room remains in MAINTENANCE until the assigned housekeeper confirms completion. Check-in and reservations also reject unresolved faults/open cleaning even if a stale room status says AVAILABLE. See [Cleaning and Maintenance](housekeeping.md).
- Mutations lock the room row with `SELECT ... FOR UPDATE`. State, timestamp and status-history actor are persisted in one transaction.
- `RoomsUseCase.assignDirectly(actor, roomId)` is the internal contract for stays. The actor must be a receptionist in the room's branch. The calling check-in use case must run in the **same transaction**, so failure to create a stay rolls back assignment and history. Do not expose a generic HTTP status setter. Reservations and housekeeping must use their own coordinated workflows and follow the same row-lock protocol.
- The integrated board now includes typed active-stay countdown/alert data, the pending reservation and the open cleaning assignment when they exist. Missing relationships remain null. Page metadata adds `branchId`, `serverTime` and configured `shiftAlertMinutes`. Reception and management can subscribe to `/api/rooms/events`; see [Real-Time Room Board](realtime-room-board.md). No guest identifiers or license plates are returned.
- The rates tab belongs to a separate API contract; rate editing is not part of HU-01-02.

## Database agreement

V1–V8 belong to the existing DBA migration sequence. V7 creates reservations/stays and V8 creates charges/payments. V9 completes room management with the three required catalog entries, nullable `room.maintenance_note VARCHAR(200)` and composite indexes for branch/active/status and branch/type filtering. Existing foreign keys, room/garage unique constraints, statuses, active flag and history table are reused. The catalog characteristics match the assignment. No rooms, prices or additional branches are fabricated.

The room migration was renamed from V7 to V9 to resolve its version collision with the DBA's earlier V7/V8. Its SQL contents are unchanged. Local databases that applied the former room V7 require a controlled migration-history correction or a development database rebuild; renaming the file alone does not repair an applied history. The local empty room database was corrected by reverting only that migration's column/index additions and history entry, then applying the DBA's V7/V8 and room V9 in order. Future independent database changes use new migrations, even when small. Substring room searches remain scoped to the selected branch; raw sort identifiers are never accepted from the client.

## Repository and error boundaries

- `RoomRepository` / `DbRoomRepository`: room lookup, paginated room search, writes and status history.
- `BranchRepository` / `DbBranchRepository`: branch lookup by ID and authorized paginated branch search. Its use case/controller are separate from room management, providing a base for the branch-management task.
- `RoomTypeRepository` / `DbRoomTypeRepository`: type lookup by ID, bounded batch lookup for one room page and the intentionally small full selector catalog.
- Room use cases coordinate the repository contracts to validate associations. They no longer query all branches/types through the room repository. Rates will have their own repository when rate management is implemented; types and prices are different responsibilities.
- `shared/domain/exception` provides `InvalidRequestException`, `ResourceNotFoundException`, `ConflictException` and `ForbiddenException`, with the common `BusinessException` base. `GlobalExceptionHandler` maps the category to HTTP 400/404/409/403 and preserves the resource-specific code. Business/domain exceptions do not know HTTP. No per-module room exception or HTTP handler is needed.

## Verification and QA handoff

Local automated verification:

```bash
./mvnw test
./mvnw -Dtest=RoomsIntegrationTests test
```

`RoomsIntegrationTests` uses disposable PostgreSQL 18.7 through Testcontainers. It covers CRUD, catalog features, mandatory fields, references, duplicate identifiers, server-enforced roles and branch scope, maintenance/history, inactive rooms, simultaneous assignments and rollback with a failed caller transaction. Swagger tests check the generated contracts. Test source changes can remain unstaged while QA prepares its suite; no test paths are globally ignored.

Manual acceptance for QA:

1. As administrator, create one room of each catalog type and consult each card. Verify branch, garage and features.
2. Submit missing/invalid branch, type or garage and duplicate room/garage identifiers. Verify the documented error and unchanged stored data.
3. Edit an available room; refresh and verify persistence. Try editing occupied/reserved rooms and verify rejection.
4. Start/end maintenance, check its note on the board and verify the actor, timestamps and transitions in history.
5. Deactivate a room: it remains visible under “Mostrar inactivas” but disappears from reception's board. Reactivate it and verify it returns.
6. Log in as receptionist and manager and inspect the board. Reception cannot select/query another branch. Neither role can mutate the catalog even by sending HTTP directly.
7. Check that kitchen/housekeeping are denied access to the catalog and board, and anonymous requests return 401.

Use the **Rooms - HU-01-02** Postman folder for API preparation. HU-01-01 integration and independent QA acceptance are still required before closing the issue.
