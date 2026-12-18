# Cleaning and Maintenance — Backend and Frontend Handoff

## Source, scope and contract decisions

This implements functional module 7 and RN-03 from the original project statement. The frontend proposal was reviewed in `autostay-frontend/docs/contrato-api-limpieza.md`, together with `src/api/housekeeping.js` and its mocks. The paths and business fields from that proposal are retained.

Important decisions against the original requirements and current backend conventions:

- The statement mentions a supervisor but defines only five roles. **The branch manager performs supervision**, matching the frontend proposal; no new role is introduced.
- All operational collections and selectors are **database-paginated objects**, not the arrays shown in the proposal. The frontend must read `data.content` and use pagination metadata. This follows the existing backend collection agreement and avoids unbounded task/fault history or room selectors.
- A repaired room is not necessarily ready to sell. **Both cleaning completion and repair completion are required** when both apply. Completing a task can return `MAINTENANCE`; resolving a fault can retain `MAINTENANCE` or `CLEANING` while cleaning is unfinished. Consumers must use the returned `roomStatus` instead of assuming availability.
- An occupied room is not forcibly vacated by a fault report, and a pending reservation/deposit is not silently cancelled. Their existing lifecycle is preserved. A reserved room with an unresolved fault cannot be checked in; cancellation/no-show transfers it to maintenance, rather than releasing it for sale.
- No guest plate, anonymous customer identifier, charge total or payment information is exposed through housekeeping endpoints.

The branch starts from updated `develop`, including orders, checkout, reservations and the team's V23 demo data. Housekeeping adds V24 without rewriting existing migrations or the team's demo data/diagrams.

### Branch manager demo accounts

V23's `gerente` account intentionally has no branch. It can use global manager board/report scope, but cannot supervise a branch's cleaning without an assigned branch. V25 adds `gerente<branchId>` for each of the three named demo branches (normally `gerente1`, `gerente2`, `gerente3`). These accounts reuse the existing demo manager's stored password hash; the migration contains no password literal and never overwrites an existing username. The global account is preserved.

Use these branch-assigned accounts, or accounts assigned by an administrator, for cleaning supervision. On a fresh seeded database, all three demo managers successfully access `/api/cleaning-tasks`, `/api/housekeepers` and `/api/fault-reports`. Three local demo integration checks also verify the required rooms/types/garages, branch inventory and operational staff coverage.

## End-to-end flow

1. Reception completes the existing financial check-out.
2. In **that same transaction**, the stay is completed, the room enters `CLEANING`, and one `cleaning_task` is created for the stay.
3. Automatic assignment chooses an active housekeeper in that branch with the fewest open tasks; ties use user ID. `assigned_by` is null for automatic assignment. If no eligible staff exists, the task stays `PENDING`, with no assignee or assignment timestamp.
4. The branch manager can assign/reassign an open task. Manual assignment stores the manager ID and assignment time. Reassigning an `IN_PROGRESS` task preserves its start time; its duration represents the whole task, not individual effort segments.
5. Only the assigned housekeeper can start and complete it. Start saves `startedAt`; completion saves `completedAt`, optional notes and server-calculated duration.
6. Completion returns the room to `AVAILABLE` only if there is no unresolved fault. Otherwise it remains/becomes `MAINTENANCE`.
7. A manager advances fault repair, or an administrator confirms repair through the existing maintenance endpoint. Availability is reconciled without skipping cleaning, evicting an active guest, cancelling a reservation or reactivating an inactive room.

Failure to create/assign the task rolls back the entire check-out, including charge, payment, stay completion, room state and history. There is no separate post-commit task creation that could leave a paid checkout without its mandatory cleaning record.

### Cleaning lifecycle

```text
PENDING -- manager assignment --> ASSIGNED -- assigned housekeeper --> IN_PROGRESS
                                                        -- completion --> COMPLETED
```

Automatic assignment creates `ASSIGNED` directly. Terminal `COMPLETED`/`CANCELLED` tasks cannot be assigned again. This API exposes no cancellation/deletion endpoint; existing cancelled history can still be explicitly queried.

### Fault lifecycle and room readiness

```text
OPEN --> IN_REPAIR --> RESOLVED
  └----------------> RESOLVED
```

No reopen or backward transition is accepted. Only one unresolved report is allowed per room. `LOW`, `MEDIUM`, `HIGH` are the accepted priorities.

| Room at reporting time | Effect |
|---|---|
| `AVAILABLE` | Becomes `MAINTENANCE` immediately |
| `CLEANING` | Becomes `MAINTENANCE`; its open task remains assigned/startable/completable |
| `MAINTENANCE` | Remains blocked; report records the fault |
| `OCCUPIED` | Remains occupied; checkout still creates cleaning, whose completion holds the room if unrepaired |
| `RESERVED` | Reservation remains pending, but check-in is blocked until repair; release/cancellation/no-show holds it in maintenance if unrepaired |

The full fault description is preserved up to 500 characters. Its room-note summary fits the existing 200-character `maintenance_note` column. Room status changes continue through `RoomsUseCase` and its lifecycle history.

## Authentication and authorization

All routes require `Authorization: Bearer <token>`. Writes use JSON. All responses below use `Cache-Control: no-store`.

| Role | Allowed operations |
|---|---|
| Housekeeper | Own task list, start/complete own assigned task, active branch room selector, report fault, own fault list |
| Manager | Branch task/fault lists, active housekeeper workload selector, assign/reassign tasks, update fault status |
| Administrator | Existing room maintenance start and repair confirmation endpoint; no access to housekeeping supervision routes |
| Receptionist | Existing checkout internally creates cleaning; no public housekeeping routes |
| Kitchen | No housekeeping routes |

Housekeeper/manager accounts must have an assigned branch. Supervision always uses that branch, not a client-supplied actor ID or branch override. Other-branch task/fault actions or another housekeeper's start/completion return `403 forbidden`. An assignment target must be an **active housekeeper in the same branch**; a receptionist, manager, inactive housekeeper or housekeeper from another branch returns `404 housekeeper_not_found`.

Staff eligibility is obtained through `identity/application/usecase/HousekeepingStaffUseCase`, not by exposing user entities, passwords or credentials to housekeeping.

## Endpoints

| Method | Route | Role | Success |
|---|---|---|---|
| GET | `/api/cleaning-tasks/mine` | Housekeeper | `200`, task page |
| GET | `/api/cleaning-tasks` | Manager | `200`, branch task page |
| PATCH | `/api/cleaning-tasks/{id}/assignee` | Manager | `200`, task |
| POST | `/api/cleaning-tasks/{id}/start` | Assigned housekeeper | `200`, task |
| POST | `/api/cleaning-tasks/{id}/complete` | Assigned housekeeper | `200`, task |
| GET | `/api/housekeeping/rooms` | Housekeeper | `200`, active room page |
| GET | `/api/housekeepers` | Manager | `200`, active staff/workload page |
| POST | `/api/fault-reports` | Housekeeper | `201`, created fault |
| GET | `/api/fault-reports/mine` | Housekeeper | `200`, own fault page |
| GET | `/api/fault-reports` | Manager | `200`, branch fault page |
| PATCH | `/api/fault-reports/{id}/status` | Manager | `200`, fault |
| DELETE | `/api/admin/rooms/{id}/maintenance` | Administrator | `200`, room with reconciled readiness |

There is no public task-creation endpoint: checkout owns creation. The existing administrator maintenance DELETE route still means **repair confirmation**, not physical deletion. It resolves open reports with the administrator ID/time and a descriptive resolution note. With unfinished cleaning it returns `MAINTENANCE`; otherwise `AVAILABLE`. The route retains the existing room JSON fields and lives in housekeeping's maintenance controller to keep module dependencies acyclic.

### Request bodies

```json
{ "housekeeperId": 22 }
```

Assignment requires a positive target ID. Start has no body. Completion accepts an optional body:

```json
{ "notes": "Room checked; towels replaced" }
```

Notes are optional, trimmed, at most 300 characters. Completion without a body is also valid.

Fault creation:

```json
{ "roomId": 8, "priority": "HIGH", "description": "The jacuzzi pump has no pressure." }
```

All three fields are required; description must be nonblank and at most 500 characters. The room must be active and in the actor's branch.

Repair update:

```json
{ "status": "RESOLVED", "resolutionNotes": "Pump replaced and tested." }
```

`status` is required; `resolutionNotes` is optional, trimmed and at most 500 characters, saved on resolution. `resolvedBy` and `resolvedAt` are server-owned.

### Collection filters and pagination

Common parameters: `q` (literal, case-insensitive substring; maximum 100 characters), `page` (zero-based, default `0`), `size` (default `20`, range `1..100`), `sort`, `direction` (`ASC`/`DESC`). Filters, count, sorting and pagination run in PostgreSQL; counts use the same role/branch/ownership predicates as rows. Sorting has deterministic ID tie-breaking. An out-of-range page returns empty `content` and the actual totals.

| List | Specific filters | Sorting | Default |
|---|---|---|---|
| Tasks and mine | `status=PENDING,ASSIGNED,IN_PROGRESS,COMPLETED`, optional `housekeeperId`; `q` searches room number/type | `id`, `createdAt`, `roomNumber`, `status` | `createdAt DESC` |
| Faults and mine | `roomId`, `status=OPEN/IN_REPAIR/RESOLVED`, `priority`; `q` searches description/room number | `id`, `reportedAt`, `roomNumber`, `status`, `priority` | `reportedAt DESC` |
| Room selector | `q` searches number/type | `id`, `number`, `roomType` | `number ASC` |
| Staff selector | `q` searches full name | `id`, `fullName`, `openTasks` | `fullName ASC` |

Task defaults include open tasks and tasks completed today. Even an explicit `status=COMPLETED` is restricted to today in `app.business-time-zone` (currently America/Guatemala), using a half-open local-day interval. Open tasks are not date-limited. `/mine` always filters the authenticated assignee; using `housekeeperId` to select someone else is forbidden. An unassigned pending task is visible to management, not to an arbitrary housekeeper.

Fault lists include resolved history and are not date-limited. `/mine` restricts the reporter as well as the branch. Priority sorting is semantic (`LOW < MEDIUM < HIGH`), not alphabetical.

Single-resource mutations take path IDs and bodies only; there are no list filters or pagination on writes.

### Task response

```json
{
  "id": 81,
  "roomId": 3,
  "roomNumber": "103",
  "roomType": "Estándar",
  "roomStatus": "AVAILABLE",
  "stayId": 45,
  "housekeeperId": 21,
  "housekeeperName": "Rosa Pérez",
  "assignedBy": null,
  "status": "COMPLETED",
  "createdAt": "2026-12-18T06:00:00Z",
  "assignedAt": "2026-12-18T06:00:00Z",
  "startedAt": "2026-12-18T06:01:00Z",
  "completedAt": "2026-12-18T06:08:30Z",
  "durationMinutes": 7.50,
  "notes": "Room checked; towels replaced"
}
```

`durationMinutes` is null until a started task is completed. Completed duration is the elapsed time, rounded to two decimal places, not a frontend timer. Reassignment preserves the task start time. This data remains available for the cleaning-time report even though the operational completed-task list only shows today.

### Fault response

```json
{
  "id": 12,
  "roomId": 8,
  "roomNumber": "108",
  "roomStatus": "MAINTENANCE",
  "reportedBy": 21,
  "reportedByName": "Rosa Pérez",
  "reportedAt": "2026-12-18T06:00:00Z",
  "description": "The jacuzzi pump has no pressure.",
  "priority": "HIGH",
  "status": "OPEN",
  "resolvedBy": null,
  "resolvedAt": null,
  "resolutionNotes": null
}
```

Room-selector rows contain `id`, `number`, `roomType`, `status`. Staff-selector rows contain `id`, `fullName`, `openTasks` for the branch. Task/fault names are read-only display projections; user account internals are never returned.

Every collection wraps its rows in the standard `{content, page, size, totalElements, totalPages, first, last}` object. Do not assume that the first selector page contains all rooms or staff.

## Frontend integration checklist

1. Keep the existing paths in `src/api/housekeeping.js`.
2. Update array consumers to use `data.content` and navigation metadata; pass filters/pagination to list requests instead of filtering a partial page locally. Reset `page=0` when filters change.
3. Use actual `roomStatus` on completion/repair, including the “repair complete, cleaning still pending” case. Do not display a successful repair as an automatically saleable room.
4. Treat `durationMinutes` as a number that may have decimals, or format it for display without changing the stored/reporting duration.
5. Enable `HOUSEKEEPING_CONNECTED` and disable the global mocks flag once the backend branch is integrated and the paginated consumers are ready. Frontend files/flags were reviewed but are not modified by this backend delivery.
6. Use real assigned-branch housekeeper/manager accounts. The demo administrator is not a substitute for those roles.

The room board's existing committed-state SSE polling observes cleaning assignments, task state/timestamps, room maintenance changes and readiness transitions without new frontend reload logic or write-side event hooks. Fault supervision endpoints remain authoritative for repair details.

## Concurrency, ownership and migration

- Checkout already locks its stay. Housekeeping then locks the room before its task/report. Completion, report creation, reassignment and repair resolution follow the same room-first order, so they cannot overwrite each other's readiness decision.
- Automatic and manual assignment additionally acquire a branch `FOR NO KEY UPDATE` lock, then lock the chosen eligible user for share. Branch assignments serialize before workload comparison; the lock remains compatible with foreign-key key-share checks. A concurrent user deactivation cannot invalidate a selected assignee before commit.
- Housekeeping writes own tasks/reports. Room lifecycle transitions go through public `RoomsUseCase` methods with mandatory participation in the caller's transaction. Staff eligibility goes through a public identity use case. Read-only name/workload/readiness projections are bounded or aggregated and do not write another module's tables or expose guest/account credentials.
- No circular application dependency is introduced: stays coordinates housekeeping; housekeeping uses rooms and identity; rooms uses a read-only readiness contract rather than depending back on housekeeping use cases.
- Existing V14 uniqueness still ensures one task per stay and one open task per room. V24 adds a unique unresolved-fault index and list indexes. Existing migrations are untouched.
- V24 recovers a pending task for the latest completed stay of a room still in `CLEANING` or `MAINTENANCE` when neither a task for that stay nor an open room task exists. It never reopens a completed task or generates one for a currently occupied room. Recovered tasks are pending so management can assign them explicitly.
- Financial checkout keeps the existing audit context; housekeeping records its actors/times and room history without fabricating monetary operations. No task, report or history deletion is exposed.

## Errors and verification

Errors use `{"code":"..."}`. Common statuses are `400 invalid_request`, `401 unauthorized`, `403 forbidden`, `404 cleaning_task_not_found/fault_report_not_found/room_not_found/housekeeper_not_found`, and business conflicts (`409`):

- `cleaning_task_not_assigned`: start outside ASSIGNED.
- `cleaning_task_not_started`: complete outside IN_PROGRESS.
- `cleaning_task_already_completed`: assignment of a terminal task.
- `cleaning_task_already_exists`: duplicate checkout/open-room task invariant.
- `cleaning_checkout_required`: internal creation without a matching completed checkout/cleaning room.
- `fault_already_open`: another unresolved report for the room.
- `invalid_fault_status`: repeated/backward/terminal repair transition.
- `room_not_cleaning`, `room_inactive`, `room_not_in_maintenance`, `room_not_ready`, `room_not_available`: incompatible operational readiness/state.
- `invalid_cleaning_time`: clock earlier than the stored start.

Local test sources are retained outside commits. Verification uses disposable PostgreSQL 18.7 and includes the complete financial checkout-to-cleaning flow, zero-staff pending tasks, manual/in-progress reassignment, both repair/cleaning orders, occupied/reserved faults, admin closure, roles/branches/ownership, input validation, SQL pagination, privacy, concurrent checkout assignment, duplicate concurrent faults, completion-versus-repair races and rollback of financial/task/room changes. The upgrade test applies V24 over V23 with old completed stays and proves that recovery does not duplicate or reopen existing tasks.

```bash
./mvnw -q clean -Dtest=HousekeepingIntegrationTests,HousekeepingMigrationTests,RoomBoardIntegrationTests,RoomBoardTransportTests,InventoryIntegrationTests,AuthenticationIntegrationTests,SwaggerIntegrationTests,PricingIntegrationTests,BranchesIntegrationTests,UserManagementIntegrationTests test
```

OpenAPI exposes the request/response types, successful statuses, security and collection parameters. The Postman collection includes role-specific housekeeping/supervision requests; choose local task, room and staff IDs and run the actions in their required lifecycle order.

### Verification result — December 18, 2026

- On the updated baseline `cfe5207`, including V23 demo data, **20 housekeeping integration checks and 1 V23-to-V24 upgrade check passed**, with no failures or errors.
- The expanded command above ran 141 checks: **136 passed**, while 5 `PricingIntegrationTests` errored during `setUp` at `DELETE FROM rate`. The new demo stays reference those rates through `stay_rate_id_fkey`.
- The same 5 setup errors were reproduced in a separate clean checkout of `cfe5207`, with no housekeeping implementation or V24. This feature does not modify pricing fixtures or remove demo business data to conceal those failures. The full suite is not claimed to be green.
- The preserved local board test fixes its rate-validity fixture to its injected clock date; this assistance remains local with all other test changes and is excluded from the commit.

### Verification after merging the updated remote base

After pulling `develop` at `55e27e3` and combining the feature, **142 directed checks passed with no failures or errors**:

```bash
./mvnw -q clean -Dtest=HousekeepingIntegrationTests,HousekeepingMigrationTests,DemoSupervisionIntegrationTests,InventoryIntegrationTests,PasswordChangeIntegrationTests,AuthenticationIntegrationTests,UserManagementIntegrationTests,RoomBoardIntegrationTests,RoomBoardTransportTests test
```

This run includes the current checkout/billing/order changes, physical adjustments, own-password flow and V25 branch-manager demo accounts. The earlier pricing-fixture limitation above is historical and separate from this successful selected integration run.
