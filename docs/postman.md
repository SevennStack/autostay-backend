# Postman Guide

## 1. Start the Application

Make sure PostgreSQL is running and `.env` contains its connection settings. Start `AutoStayApplication` in IntelliJ with the `local` profile, or run:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Flyway applies the migrations on initialization, including the demo account: username `admin`, password `admin1234`, role `Administrador`, assigned to `Sucursal Central`. V4 stores role names in Spanish.

## 2. Import the Collection

Import [AutoStay.postman_collection.json](postman/AutoStay.postman_collection.json) into Postman.

Open the collection's **Variables** tab and set local values:

| Variable | Value |
|---|---|
| `baseUrl` | `http://localhost:8080` |
| `username` | `admin` |
| `password` | `admin1234` |
| `newPassword` | Set only in local values before the manual own-password request; leave empty for other flows |
| `accessToken` | Leave empty; successful login fills it |
| `branchId` | Existing branch ID (demo: `1`) |
| `productId` | Existing active product ID for inventory; fill locally before running the inventory folder |
| `cleaningTaskId` / `housekeeperId` / `faultReportId` | Choose local IDs from the appropriate housekeeping/supervision list before running actions |
| `roomTypeId` | Filled by the room-type catalog request |
| `roomId` | Filled by the create-room request |
| `roomNumber` / `garageNumber` | Unused identifiers within the selected branch, up to 10 characters |
| `page` / `size` | Zero-based page (default `0`) and size (default `20`, maximum `100`) |

The collection includes the fictional demo credentials. Keep any other credentials and issued tokens in local variable values. The login request uses **No Auth**; protected requests inherit the collection's Bearer authentication.

## 3. Login

Send **01 - Login**:

```http
POST {{baseUrl}}/api/auth/login
Content-Type: application/json
```

```json
{
  "username": "{{username}}",
  "password": "{{password}}"
}
```

Expected: **200 OK**, with only `{"token":"<opaque-token>"}`. The post-response script saves `token` in the collection's `accessToken` variable. User details are obtained separately through `/api/auth/me`.

For manually created requests, select **Authorization → Bearer Token** and enter `{{accessToken}}`. Do not include the word `Bearer` in that field; Postman adds it.

## 4. Check the Authenticated User

Send **02 - Current User**:

```http
GET {{baseUrl}}/api/auth/me
Authorization: Bearer {{accessToken}}
```

Expected: **200 OK**, containing the user ID, username, role (`Administrador` for the demo account), and the ID of `Sucursal Central`. API role values are `Administrador`, `Gerente`, `Recepcionista`, `Camarera`, and `Cocina`.

## 5. Register Activity

Send **03 - Register Activity**:

```http
POST {{baseUrl}}/api/auth/activity
Authorization: Bearer {{accessToken}}
```

No body is needed. Expected: **200 OK** with a renewed `expiresAt`. Ordinary reads do not renew expiration.

## 6. Logout and Verify Revocation

Send **04 - Logout**. Expected: **204 No Content**.

Then send **05 - Reuse Revoked Token**. It repeats the current-user request with the same token and should return **401 Unauthorized**. Log in again to obtain a new token.

## Additional Checks

| Check | Expected result |
|---|---|
| Call `/api/auth/me` without Authorization | `401 unauthorized` |
| Log in with a wrong password | `401 invalid_credentials` |
| Submit an invalid username format or malformed JSON | `400 invalid_request` |
| Make five consecutive wrong-password attempts | Account locked for 10 minutes; correct password also returns `401` during the lock |
| Wait 30 minutes without calling `/api/auth/activity` | Token expires and protected requests return `401` |

The collection includes authentication, room management and inventory; it does not deliberately lock the account. Wrong-password attempts are counted, so avoid repeated accidental requests with an outdated password.

## Rooms — HU-01-02

After login, run the **Rooms - HU-01-02** folder **before logout**. The catalog request saves a real `roomTypeId`; creation saves `roomId` for the following requests. Set `branchId` to an existing branch. Creation must return 201; if it fails, the old `roomId` is cleared so later requests do not modify a previous room accidentally.

The folder includes consultation, update, maintenance, board, logical deletion and optional reactivation. A room number and garage remain reserved even after logical deletion; use new identifiers for another run or reactivate/update the existing room.

Room and branch lists return a paginated object: read `content` for rows and `totalElements` / `totalPages` for navigation. List requests include page, size and sort. Branches also accept `q` for name search. Only the small room-type selector catalog remains an array. Request 12 demonstrates combined type/status/active/code filtering. See the [frontend API handoff](rooms-api-frontend.md) for accepted queries and request/response JSON.

To verify authorization, log in with locally prepared manager/receptionist credentials: board reads should succeed within the actor's branch permissions and every `/api/admin/rooms/**` operation must return 403. Reception querying another branch also returns 403. See [Rooms](rooms.md) for rules, errors and the QA handoff.

## Inventory — Module 8

Run **Inventory - Module 8** after administrator login and before logout. Set `branchId` and `productId` to existing records. Product catalog management belongs to the orders module, so this folder does not create a product. Initialization is performed once per branch/product; repeating it returns `409 inventory_already_exists` without replacing stock.

Each successful entry request adds units again. The example enters 12 units and then sets the minimum to 15, demonstrating a low-stock alert on a newly initialized balance. Existing balances may yield different results. Use the stock, movement and unresolved-alert queries to inspect the outcome. Replenishment to at least the minimum resolves alerts automatically while retaining history. See [Inventory](inventory.md) for the complete API, concurrency and order integration contract.

Request 09 records a physical-count ADJUSTMENT: a nonzero signed integer delta with a required note. A negative result is rejected with `400 negative_stock`. Repeating a successful adjustment applies the delta again. Balance responses now include `categoryName`; use request 03 to inspect the updated stock after a correction.

The remaining rooms/user handoffs in `docs` are included for the documentation teammate. [Backend module assessment](backend-module-assessment.md) records why inventory was selected and what remains for the other assigned modules.

## Real-time room board

The **Room board - SSE (reception or management)** folder requires logging in as a receptionist or manager, not the administrator used for inventory/room writes. The existing login request fills `accessToken` for that account. Select an authorized `branchId`; reception is restricted to its assigned branch. Do not run the SSE request through a sequential collection runner: it remains open until timeout, disconnection or session termination. Open it manually, observe `board-ready`, and fetch the snapshot in a second request. Perform an authorized change from another client to observe `board-changed`.

The snapshot preserves pagination and adds operational relationships, server time and the warning threshold. See [Real-Time Room Board](realtime-room-board.md) for event payloads, refresh/reconnect rules, timeout settings and a `curl -N` example. An administrator receives `403` on the stream by design, while retaining its existing snapshot access.

## Housekeeping and maintenance — Module 7

The new housekeeping folders require separate housekeeper/branch-manager logins. The shared `accessToken` is filled by the login request; the administrator cannot substitute for these roles. Tasks are created inside checkout and automatically assigned to an active housekeeper with the lowest branch workload, or left pending if none exists.

Choose `cleaningTaskId`, `housekeeperId`, `faultReportId` and `roomId` from the corresponding authorized lists. All lists return `content` plus pagination metadata. Start requires an assigned task; completion requires a started task owned by the current housekeeper. Run requests in the relevant lifecycle order, rather than replaying terminal actions blindly. Manager reassignment targets only an active housekeeper of the same branch.

Always inspect actual `roomStatus`: a resolved repair does not skip unfinished cleaning, and completed cleaning does not bypass an unresolved fault. The existing administrator maintenance closure also reconciles those records. See [Cleaning and Maintenance](housekeeping.md) for exact payloads, differences from the proposed frontend array contract, scope, concurrency, V24 recovery and verification.

## Own password change — all roles

The manual own-password request uses `/api/auth/password` with the local `password` and `newPassword` values. Success returns 204, keeps the current token and revokes other sessions. Update the local login password afterward. Wrong current passwords increment the existing lockout counter; malformed or invalid new-password requests do not. The complete policy, error codes and UTF-8 limit are in [Own Password Change](password-change.md).

## Troubleshooting

- **Connection refused:** confirm that the backend started on port 8080.
- **Login returns 401:** verify case-sensitive username, password, account state, and lock deadline. Migrations run once and do not reset account changes on application restart.
- **Protected request returns 401 after login:** check that the collection has the latest `accessToken`, and that no environment variable with the same name shadows it.
- **Database startup error:** check the `local` profile and PostgreSQL connection values.
