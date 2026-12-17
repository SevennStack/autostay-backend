# Real-Time Room Board — Backend Contract

## Functional scope

The original statement's module 3 requires reception and management to see rooms by state and remaining stay time, receive expiring-shift warnings, and update without reloading the page. This implementation supplies a database-backed REST snapshot and a branch-scoped Server-Sent Events (SSE) channel. All changes are backend-only.

- `GET /api/rooms`: filtered, sorted, paginated operational snapshot.
- `GET /api/rooms/events?branchId=1`: authenticated SSE invalidation channel for reception and management.
- The snapshot includes the active stay, pending reservation and open cleaning task. Missing relationships are `null`, rather than fabricated operational data.
- The board never assigns rooms, expires reservations, completes cleaning or calculates charges. Those operations remain in their owning modules.

## Architecture and change detection

`RoomBoardUseCase` coordinates the existing room list authorization/pagination policy, typed operational projections and the configured warning threshold. Its list transaction uses `REPEATABLE_READ`: count, room content, relationships and configuration share the same database snapshot. The bounded relationship lookup loads only IDs from the requested page (maximum 100).

`DbRoomBoardRepository` uses the existing V18 `v_room_board` view and read-only joins to reservations, cleaning tasks and assigned staff names. It selects no plate or anonymous customer code. It writes no operational table and imports no other module's persistence implementation. The board projection is an explicit read-only cross-module query, following the same rationale as reporting queries.

`RoomBoardPolling` checks active subscriber branches every two seconds by default. PostgreSQL computes one aggregate fingerprint per subscribed branch, not one full room list per connection. The fingerprint covers active room data, active stay, pending reservation, cleaning assignment, the warning configuration and the current warning/expiry condition. The application receives only the fingerprint, not an unbounded room collection.

This polling happens in an independent scheduler transaction, so it sees committed data only. There is no network delivery inside a business transaction. It also detects changes from modules that have not adopted event publishing, administrative catalog updates, direct committed database maintenance and time-based alert boundaries. No change to check-in, billing, reservations or cleaning write workflows is needed to publish notifications.

Ticking remaining seconds are deliberately excluded from the fingerprint. Otherwise every second would invalidate every occupied-room page. Clients render countdowns from the snapshot's server time and scheduled end; a transition to warning/expiry still produces an invalidation without a database write.

This is near-real-time state synchronization, with detection normally at the next poll. Several changes between polls can be coalesced into one notification. SSE is not a durable audit/event log, and its revision is an opaque state hash, not a monotonic sequence or security credential. No additional dependency, broker or migration is required.

## Roles and branch authorization

| Operation | Administrator | Manager | Receptionist | Housekeeper / kitchen |
|---|---|---|---|---|
| `GET /api/rooms` | Existing read access retained | Any selected branch | Assigned branch only | Denied |
| `GET /api/rooms/events` | Denied | Any selected branch | Assigned branch only | Denied |

The streaming roles follow the statement. Existing administrator snapshot access is retained for compatibility with room administration. Since the snapshot contains no guest identifiers, the new relationships do not expose plates to administrators.

`branchId` defaults to the actor's assigned branch. A manager without a branch must select one. A receptionist without a branch cannot subscribe. A nonexisting selected branch returns `404 branch_not_found`. The stream parameter is authorization scope, not list filtering; filters, sort and pagination belong to the snapshot request only.

Bearer authentication is required in the `Authorization` header. No token is accepted from URL parameters or cookies. Every refresh revalidates the token, account role and branch before sending a change or heartbeat. Logout, token revocation, account disablement/locking and idle expiry terminate access. Permission changes are also checked on open connections.

Neither opening the stream, polling, delivering events nor sending heartbeats calls `/api/auth/activity`. The existing 30-minute idle expiry is preserved. The client should register only genuine user activity through the established authentication contract.

Spring Security permits the internal asynchronous completion dispatch after an initially authenticated request. It does not make an anonymous initial SSE request accessible; the stream's own refresh authorization continues throughout the connection.

## REST snapshot

Existing filters are preserved: `branchId`, `roomTypeId`, `status`, `active`, `q`, `page`, `size`, `sort`, `direction`. Only active rooms appear; `active=false` is rejected. Defaults remain page `0`, size `20` (maximum `100`), sort `number`, direction `ASC`. Number/garage sorting is textual, with deterministic ID tie-breaking. All filters and pagination execute in PostgreSQL.

```http
GET /api/rooms?branchId=1&status=OCCUPIED&page=0&size=20&sort=number&direction=ASC
Authorization: Bearer <token>
```

Example response:

```json
{
  "content": [
    {
      "id": 12,
      "branchId": 1,
      "number": "012",
      "garageNumber": "G012",
      "roomType": "Estándar",
      "status": "OCCUPIED",
      "statusSince": "2026-12-17T18:00:00Z",
      "maintenanceNote": null,
      "stay": {
        "id": 45,
        "stayShiftCode": "3H",
        "checkInAt": "2026-12-17T18:00:00Z",
        "scheduledEndAt": "2026-12-17T21:00:00Z",
        "remainingSeconds": 600,
        "overdueSeconds": 0,
        "alert": "EXPIRING_SOON"
      },
      "reservation": null,
      "housekeeper": null,
      "cleaning": null
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true,
  "branchId": 1,
  "serverTime": "2026-12-17T20:50:00Z",
  "shiftAlertMinutes": 15
}
```

All timestamps are UTC. All rooms in the page use the same `serverTime`, which is present even when the page is empty.

`reservation`, when present, is `{"id":7,"expectedArrivalAt":"2026-12-17T22:00:00Z"}` and represents only a `PENDING` reservation. `cleaning` represents an open task (`PENDING`, `ASSIGNED`, `IN_PROGRESS`) with `id`, `status`, nullable `housekeeperId`/`housekeeperName`, `createdAt`, nullable `assignedAt` and nullable `startedAt`. The existing `housekeeper` string is retained and populated with the assigned person's name; detailed assignment information is in `cleaning`.

### Alert rules

The threshold is read from `system_configuration.shift_alert_minutes`, seeded to **15** by V18. It must be a positive integer; invalid/missing configuration fails rather than silently inventing a business value.

| Condition at server time | Alert |
|---|---|
| No active stay | No stay/alert |
| End is farther away than the configured warning threshold | `ON_TIME` |
| End is within the threshold, including exactly its start | `EXPIRING_SOON` |
| End has been reached, including exact equality | `EXPIRED` |

`remainingSeconds` and `overdueSeconds` are nonnegative integer seconds. Reaching expiry does not change an occupied room into available. RN-02's tolerance/overtime billing is still calculated on the server by pricing/billing; the visual counter is not a source of monetary amounts.

## SSE wire contract

```http
GET /api/rooms/events?branchId=1
Authorization: Bearer <token>
Accept: text/event-stream
```

The response uses `Cache-Control: no-store` and `X-Accel-Buffering: no`. Reverse proxies should preserve streaming and allow an idle timeout longer than the heartbeat interval.

```text
event:board-ready
id:30e5a7ec294204b4160914431cadccfa
retry:2000
data: {"branchId":1,"revision":"30e5a7ec294204b4160914431cadccfa","serverTime":"2026-12-17T20:50:00Z","shiftAlertMinutes":15}

```

| Event | Client action |
|---|---|
| `board-ready` | Fetch the currently selected REST page, including on every reconnect |
| `board-changed` | Refetch the page with its existing filters; a room may enter/leave it or alter its totals |
| `heartbeat` | Connection is alive; no room-data refresh is required solely for this event |
| `session-ended` | Stop reconnecting and handle `unauthorized` or `forbidden` |
| `board-error` | Stream is closing with `stream_unavailable`; reconnect with bounded backoff and resynchronize |

Ready/change/heartbeat share the data shape shown above. Session/error events contain `{"code":"unauthorized","serverTime":"..."}` (or the applicable code) and are followed by connection completion. Once HTTP streaming has started, termination uses an SSE event rather than trying to change the already committed HTTP status.

There is no `Last-Event-ID` replay. A reconnect always receives `board-ready`, even when the caller supplies an older ID. Subscribe first, then fetch after ready; this removes the initial fetch/subscription gap. If a change arrives during an in-flight fetch, queue a trailing refresh rather than dropping the notification. Coalesce bursts of notifications, keep the selected scope, and prevent an older response from overwriting a newer one. If the selected page is now out of range, move to a valid page and fetch again.

For browser integration, native `EventSource` does not support adding the existing Bearer header. Use streaming `fetch` or an SSE client supporting request headers; handle chunk boundaries, UTF-8 decoding, CRLF/LF framing and cancellation with `AbortController`. This change does not introduce cookie authentication or move tokens into URLs. Close the previous stream when switching branches or leaving the screen. Avoid registering automatic background refreshes as user activity.

Manual backend-only check with locally supplied environment variables:

```bash
curl -N -H "Authorization: Bearer $AUTOSTAY_TOKEN" \
  -H "Accept: text/event-stream" \
  "http://localhost:8080/api/rooms/events?branchId=$AUTOSTAY_BRANCH_ID"
```

Use a receptionist or manager token. From a second client, perform an authorized check-in or room maintenance change; only listeners of that room's branch should receive `board-changed` on the next poll. No token is stored in this document or the repository.

## Technical settings and resource lifecycle

Settings can be overridden through Spring configuration or command-line properties:

| Property | Default | Meaning |
|---|---|---|
| `app.board.poll-interval` | `2s` | Fixed delay between subscribed-branch checks; also advertised reconnect delay |
| `app.board.heartbeat-interval` | `15s` | Send a heartbeat if no successful delivery occurred during this interval |
| `app.board.stream-timeout` | `5m` | Maximum HTTP connection duration; reconnect on normal EOF |
| `app.board.max-connections` | `100` | Maximum simultaneously registered streams per backend instance |

All values must be positive. Heartbeats and session revalidation are evaluated at poll cadence. Detection delay includes database/runtime scheduling. Connection timeout is technical and independent of idle-session expiry; reconnecting does not extend the session.

Delivery runs on virtual threads outside database transactions. Each subscription allows at most one in-flight delivery, so a slow client cannot accumulate an unbounded task queue or block the scheduler's other subscribers. A later poll retries state synchronization if a delivery was busy. Completion, timeout, client error and application shutdown release subscriber registrations; the application also shuts down its delivery executor.

Every backend instance polls the shared database for its own active subscriber branches. No in-memory-only business state or sticky session is required, and reconnecting to another instance obtains a fresh snapshot. A large deployment may replace polling with a durable change feed while retaining the REST/SSE contracts.

## Errors and verification

Before streaming starts, errors remain JSON: `400 invalid_request` for invalid branch parameters, `401 unauthorized`, `403 forbidden`, `404 branch_not_found`, and `409 board_connection_limit`. REST retains its existing room query errors. OpenAPI documents the operational snapshot and `text/event-stream` endpoint. Error JSON has an explicit content type so an SSE `Accept` header does not accidentally turn a branch validation error into a serialization failure.

Local verification uses disposable PostgreSQL 18.7, not the development database:

```bash
./mvnw -Dtest=RoomBoardIntegrationTests,RoomBoardTransportTests test
```

The checks cover typed stays/reservations/cleaning, configured alert boundaries, countdown privacy, list pagination/scope, branch-isolated SSE, changes after check-in, heartbeat behavior, time-only transitions, threshold changes, room removal, no exposure of uncommitted/rolled-back updates, logout/expiry/permission termination, no idle-time extension, reconnect resynchronization, stream limits and OpenAPI. A real HTTP/Tomcat connection verifies automatic scheduler delivery, heartbeat framing, stream timeout/EOF and reconnect. Test sources remain local and are excluded from feature commits as requested.

Initial feature verification on December 17, 2026: **16 integration checks and 1 real HTTP transport check passed**, with no failures or errors. The existing billing cleanup failures reproduced on the baseline remain a separate test-suite issue; they are not resolved by the board implementation.

After merging inventory and the board into `develop`, the selected regression run passed **120 checks, 0 failures, 0 errors**:

```bash
./mvnw -q -Dtest=RoomBoardIntegrationTests,RoomBoardTransportTests,InventoryIntegrationTests,AuthenticationIntegrationTests,SwaggerIntegrationTests,PricingIntegrationTests,BranchesIntegrationTests,UserManagementIntegrationTests test
```

This verifies the integrated changes and the shared authentication/error handling without claiming that the preexisting full-suite cleanup issues have been fixed.
