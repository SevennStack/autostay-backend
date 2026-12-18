# Inventory — Backend Implementation and Integration

## Functional source and scope

The original project statement, functional module 8, requires stock control, entries and minimum-stock alerts, available to the administrator. Module 6 additionally requires orders to deduct inventory. Its demo scenario expects an order that leaves stock below the configured minimum to generate an alert.

This implementation provides:

- Product stock balances per branch, with a configurable minimum for each branch/product pair.
- Explicit initialization at zero units, followed by traceable positive entries.
- Database-filtered, sorted and paginated stock, movement and alert collections.
- Atomic entries and an internal transactional deduction contract for the orders module.
- Signed physical-count adjustments with a required explanatory note, without overwriting movement history.
- Low-stock alerts using the existing V12 trigger, with automatic resolution after replenishment or threshold replacement.
- Administrator authorization at both the HTTP boundary and application use case; internal order deductions require reception in the order's branch.

Product/category management belongs to `orders`. Products must already exist before initializing their inventory. The integrated backend now exposes the product catalog at `/api/catalog/products` and the order lifecycle. Stock balances include `categoryName` from the persisted product category. There is no frontend change or background inventory cache.

## Decisions and ambiguities

1. **Below minimum means strictly less than the minimum.** Equality is sufficient stock, matching the existing V12 trigger and the demo wording. Zero stock with a zero minimum does not raise a low-stock alert.
2. **Minimums are per product and branch**, not a hard-coded global number. Units are positive integers, consistent with the existing schema. Monetary product prices are not changed by inventory.
3. **Initialization is not a stock adjustment.** It creates a zero balance; all initial units are entered through a movement. Repeated initialization returns a conflict instead of overwriting stock.
4. **Replenishment resolves alerts automatically.** Alerts preserve the stock/minimum snapshot that caused them. A changed minimum resolves alerts for the old threshold; the existing trigger creates a new alert if the new threshold is unmet. Repeating the same minimum or continuing below it does not create repeated alerts.
5. **All public inventory endpoints require administrator access**, following the role menu. An administrator may explicitly select any existing branch. If no branch is selected, the account's assigned branch is used. An account without a branch must select one. Manager reporting remains the responsibility of the reporting module.
6. **History is append-only through this API.** No movement or balance deletion, direct balance replacement, arbitrary exit, or alert-dismissal endpoint is exposed. Physical corrections are separate ADJUSTMENT movements. Order cancellation uses the existing transactional `returnForCancelledOrder` compensating ENTRY contract; it never deletes an exit or repeats deduction.

## HTTP contract

All routes require `Authorization: Bearer <token>` and return `Cache-Control: no-store`. JSON names and timestamps use the backend's English identifiers and UTC instants.

| Method | Path | Body | Success |
|---|---|---|---|
| GET | `/api/admin/inventory` | — | `200`, page of stock balances |
| GET | `/api/admin/inventory/movements` | — | `200`, page of movement history |
| GET | `/api/admin/inventory/alerts` | — | `200`, page of alert history |
| GET | `/api/admin/inventory/{branchId}/{productId}` | — | `200`, one stock balance |
| POST | `/api/admin/inventory/{branchId}/{productId}` | `{"minimumStock": 5}` | `201`, zero balance and `Location` header |
| PUT | `/api/admin/inventory/{branchId}/{productId}/minimum` | `{"minimumStock": 8}` | `200`, updated balance |
| POST | `/api/admin/inventory/{branchId}/{productId}/entries` | `{"quantity": 12, "note": "Supplier delivery"}` | `201`, new movement |
| POST | `/api/admin/inventory/{branchId}/{productId}/adjustments` | `{"quantity": -2, "note": "Damaged cans counted"}` | `201`, ADJUSTMENT movement |

`minimumStock` is required and nonnegative. Entry `quantity` is required and strictly positive. `note` is optional, trimmed and limited to 200 characters. Actor ID and timestamps are obtained by the backend, not supplied by the client. Entries are additive: resending a successful entry request records another entry. Clients must not blindly retry an entry after an ambiguous network failure; consult movement history first. Order-item deduction has separate idempotency protection.

### Physical-count corrections

Adjustment `quantity` is a **signed, nonzero integer delta**, not the resulting balance. It must fit a signed 32-bit integer; fractional quantities and out-of-range numbers return `400 invalid_request`. `note` is mandatory, nonblank after trimming and at most 200 characters. The administrator and timestamp come from the server.

The use case locks the branch/product balance, adds the delta using overflow-safe arithmetic, writes one ADJUSTMENT and reconciles alerts in the same transaction. A negative resulting stock returns `400 negative_stock`; overflow returns `409 stock_limit_exceeded`. Neither rejection changes stock, history or alerts. Positive deltas can resolve an alert and negative deltas can raise one through the existing V12 trigger. Continuing below the same minimum does not duplicate alerts.

Physical corrections are allowed for inactive products because those units still need to match a physical count; new merchandise entries and order deductions retain their active-product requirement. Like entries, adjustments are additive rather than idempotent: inspect history before retrying an uncertain response. The endpoint returns the movement; the frontend's existing follow-up balance GET returns updated stock and `categoryName`.

### Collection parameters

Common to all three lists:

| Parameter | Meaning |
|---|---|
| `branchId` | Positive branch ID; defaults to the authenticated account's branch |
| `productId` | Optional positive product ID |
| `q` | Literal case-insensitive substring of product name; maximum 100 characters; blank ignored |
| `page` | Zero-based, default `0` |
| `size` | Default `20`, minimum `1`, maximum `100` |
| `sort` | Endpoint-specific allowlist below |
| `direction` | `ASC` (default) or `DESC` |

Endpoint-specific parameters:

| Collection | Additional filters | Sort fields (default in bold) |
|---|---|---|
| Stock | `lowStock=true/false` | `productId`, **`productName`**, `stock`, `minimumStock` |
| Movements | `type=ENTRY/EXIT/ADJUSTMENT`, `from`, `until` | `id`, **`movedAt`**, `quantity`, `productName` |
| Alerts | `resolved=true/false`, `from`, `until` | `id`, **`createdAt`**, `stock`, `productName` |

Date bounds are ISO-8601 instants, for example `2026-12-17T00:00:00Z`. `from` is inclusive and `until` exclusive; when both exist, `from` must precede `until`. Filters combine with AND and counts use identical predicates. SQL LIKE metacharacters in `q` are escaped, so `%` searches for a literal percent sign. Unsupported sort fields and filters belonging to another collection return `400`. Omitted `resolved` includes both resolved and unresolved history. Stock lists include inactive products for visibility, but new stock receipts/deductions for an inactive product are rejected.

Example queries:

```http
GET /api/admin/inventory?branchId=1&lowStock=true&sort=stock&direction=ASC&page=0&size=20
GET /api/admin/inventory/movements?branchId=1&type=ENTRY&sort=movedAt&direction=DESC
GET /api/admin/inventory/alerts?branchId=1&resolved=false&sort=createdAt&direction=DESC
```

Single lookups and writes do not accept list filters or pagination. They identify branch and product in the path.

### Stock response

```json
{
  "branchId": 1,
  "productId": 7,
  "productName": "Water",
  "productActive": true,
  "stock": 12,
  "minimumStock": 5,
  "lowStock": false,
  "categoryName": "Drinks"
}
```

### Movement response

```json
{
  "id": 31,
  "branchId": 1,
  "productId": 7,
  "productName": "Water",
  "type": "ENTRY",
  "quantity": 12,
  "orderItemId": null,
  "userId": 1,
  "movedAt": "2026-12-17T18:00:00Z",
  "note": "Supplier delivery"
}
```

An order consumption is `EXIT` with a negative quantity and a real `orderItemId`. Physical-count corrections are `ADJUSTMENT` with either sign and a required note; they have no order item. Order cancellation returns units through a compensating ENTRY linked to the original order item.

### Alert response

```json
{
  "id": 9,
  "branchId": 1,
  "productId": 7,
  "productName": "Water",
  "stock": 1,
  "minimumStock": 5,
  "createdAt": "2026-12-17T19:00:00Z",
  "resolved": false,
  "resolvedAt": null
}
```

All lists wrap their rows in the standard pagination object:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true
}
```

### Errors

Errors use `{"code":"..."}`. Missing/expired authentication returns `401`; a different role returns `403 forbidden`.

| Status | Code | Meaning |
|---|---|---|
| 400 | `invalid_request` | Invalid identifier, body, filter, date range, pagination or sort |
| 400 | `negative_stock` | Physical-count delta would leave fewer than zero units |
| 400 | `branch_required` | No explicit branch and no branch assigned to the administrator |
| 404 | `branch_not_found` | Selected branch does not exist |
| 404 | `active_product_not_found` | Initialization requires an existing active product |
| 404 | `inventory_not_found` | No stock balance for this branch/product pair |
| 409 | `inventory_already_exists` | Initialization would replace an existing balance |
| 409 | `product_inactive` | Receipt or deduction attempted for an inactive product |
| 409 | `stock_limit_exceeded` | Entry would overflow the integer stock column |

## Orders integration contract

Inject `InventoryUseCase` and invoke:

```java
InventoryMovement deductForOrder(AuthenticatedUser actor, int orderItemId);
```

This operation has `Propagation.MANDATORY`: it cannot run without the caller's transaction. The order use case must:

1. Authenticate and authorize the receptionist; validate and lock the active stay/order under its own lifecycle protocol.
2. Set the existing `AuditUserContext` for the order's financial audit triggers.
3. Save the order and its immutable product/quantity items.
4. Deduct each item using the generated item ID. For multi-product operations, use ascending product ID order to keep inventory locks consistent.
5. Commit the order, item records, stock changes, movements and generated alerts together. Any exception must roll back the complete transaction.

The inventory adapter reads an integration projection joining order item, order, stay and room to obtain trusted branch, product, quantity and active status. It locks the item and writes only inventory-owned tables. This is an explicit bounded read-only cross-module query; it does not import another module's persistence implementation or expose its database entities. Once orders has a public query contract, that projection can be supplied through it.

The receptionist must belong to the order's branch. Cancelled/charged orders and inactive stays are rejected. Missing items return `404 order_item_not_found`; insufficient units return `409 insufficient_stock`; an invalid lifecycle returns `409 order_not_active`. Repeating a deduction for the same unchanged item returns its existing EXIT movement. If product, branch or quantity changed after deduction, it returns `409 order_item_changed`.

There is intentionally no public endpoint accepting an arbitrary negative quantity or client-provided branch/quantity for a sale. This prevents bypassing the order record and its permissions. The caller must prevent concurrent edits/cancellations through its stay/order locks; inventory's item lock and stock lock do not replace the order lifecycle transaction.

The administrative adjustment endpoint is a physical-count correction, with a mandatory explanation; it is not an order/sale endpoint and is unavailable to reception and kitchen.

## Transactions, schema and architecture

- `InventoryUseCase` coordinates authorization, validation, row locks, stock changes, movement insertion and alert reconciliation.
- Repository contracts and framework-free DTOs/enums live in `inventory/domain`; JDBC implementations are in `inventory/infrastructure/db`; HTTP requests/responses/controllers are in `inventory/infrastructure/http`.
- Existing tables are from V11/V12. Existing alert creation remains in the V12 trigger; it runs in the same transaction as the stock update. No existing migration was modified.
- V20 adds a unique partial index for one `EXIT` per order item. A duplicate preexisting EXIT for the same item must be investigated before migrating; the migration does not erase history to conceal duplicates.
- Stock writes acquire `SELECT ... FOR UPDATE` on `(branch_id, product_id)`. With PostgreSQL's default `READ COMMITTED`, competing entries/deductions read the latest committed balance after waiting. The database's nonnegative stock constraint remains the final invariant.
- Order-item locks serialize retries. The V20 unique index provides an additional database invariant.
- Collections use `REPEATABLE_READ` so count and page content share a snapshot; ordering has deterministic ID tie-breaking. Filtering, sorting and pagination execute in PostgreSQL, not in memory.
- Entries record server-selected user and time in `inventory_movement`; inventory does not create a payment or monetary charge. Financial order auditing stays within the order transaction.

## Verification handoff

Local integration checks run with Testcontainers and PostgreSQL 18.7, including migrations from an empty database. The test source remains local by agreement and is not part of the feature commit.

```bash
./mvnw -Dtest=InventoryIntegrationTests test
```

Checks cover initialization, entries, minimum changes, alert snapshots and resolution, branch filtering, pagination and sort, literal search, time filters, body validation, all role boundaries, inactive products, integer overflow, atomic rollback, order idempotency, changed/cancelled order rejection, concurrent receipts, and competing orders that would oversell. The OpenAPI check verifies discovery of inventory routes and required quantity validation.

For the original demo scenario, orders must call the internal contract after persisting an item. With stock `5`, minimum `2` and order quantity `4`, the committed result is stock `1`, one EXIT of `-4`, and one unresolved alert. A competing order cannot sell more units than remain. A failed order leaves no inventory changes or alert from that failed transaction.

### Verification status on December 17, 2026

- `./mvnw -q -Dtest=InventoryIntegrationTests test`: **18 run, 0 failures, 0 errors** on isolated PostgreSQL 18.7, including V1–V20 migration application.
- The full `./mvnw -q test` run also exposed existing suite compatibility problems: eight `BillingUseCaseIntegrationTests` and one `DbBillingRepositoryIntegrationTests` error during cleanup because V15 forbids deleting stays/charges (`RN081`). These same nine errors were reproduced in a separate clean checkout of baseline `c6f87c8`, which has no inventory implementation or V20 migration.
- One preserved, untracked local `RoomsIntegrationTests` fixture tries `AVAILABLE -> CLEANING`, rejected by V17 (`RM001`). Its setup must use a valid lifecycle transition. This is outside inventory and is not a changed production room rule.
- An inventory OpenAPI assertion found that explicit successful response annotations were needed; those annotations were added, and the final inventory run above passes. The full suite is not claimed to be green.

Pending-list review on December 18: **26 inventory integration checks passed**, including signed corrections, required notes, integer validation, category labels, alert creation/resolution, concurrent corrections, overflow, inactive-product counts and rollback. Frontend can enable `ADJUSTMENTS_CONNECTED` when this branch is integrated; the flag was not changed by the backend.
