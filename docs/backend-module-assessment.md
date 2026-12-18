# Backend Module Assessment — December 17, 2026

## Updated baseline

This assessment compares the original project statement with backend `develop` at `c6f87c8`, after `git pull --ff-only origin develop`. That pull includes check-in, cash-register operations, reservation configuration and the dashboard SQL view. Merging the previous `feature/realtime-room-board` branch into this updated baseline returned `Already up to date`: that branch contained no separate implementation commits, so there were no merge conflicts.

The local documentation and tests were preserved separately from implementation work. Feature work starts on `feature/inventory-management`, created from this updated baseline.

## Candidate comparison

| Assigned module | Original requirement | Existing baseline | Work still needed | Assessment |
|---|---|---|---|---|
| Real-time board | Rooms by state, remaining stay time, expiring-shift alerts; reception and management; no page reload | Paginated `GET /api/rooms`; SQL `v_room_board`; configurable `shift_alert_minutes=15`; check-in writes | Integrate typed operational data into responses, push transport, branch-scoped subscriptions, session expiry, post-commit notifications, reconnect resynchronization and temporal-alert policy | Feasible now, not technically blocked. The SQL view alone is not a real-time API. Its `now()` values are evaluated only when queried. |
| Reservations | Deposit of 30%, expected arrival, automatic no-show at 20 minutes with deposit retention and room release | Reservation schema, one pending reservation per room, configuration service and global settings | Create/list/query/cancel flows, transactional deposit/payment integration, reserved-room arrival integration and automatic no-show processing | Depends on coordination with billing and stays. Direct check-in currently accepts available rooms rather than fulfilling a reservation. |
| Cleaning and maintenance | Create cleaning after checkout, assign staff, track time, confirm readiness, report faults | Cleaning/fault tables, room states and administrator maintenance commands | Task API, authorized assignment/start/completion, fault handling, checkout integration and room lifecycle coordination | Valuable next step, but automatic task creation requires coordination with the checkout owner. The statement mentions a supervisor although only five roles exist; assigning that responsibility needs an explicit decision. |
| Inventory | Stock balances, stock entries and minimum alerts for administrators; order consumption | Product/order tables; inventory, movements and low-stock-alert tables and creation trigger; no Java inventory workflows | Administrator API, row-locked receipts and deductions, movement history, alert lifecycle, order integration contract | Selected: bounded backend scope with existing schema and limited dependencies. Product catalog/order HTTP work remains owned by its corresponding module. |

## Selected implementation

Inventory is selected to produce a usable administrator backend immediately while providing a transaction-safe integration point for orders. See [Inventory](inventory.md) for endpoints, requests/responses, business decisions, concurrency strategy, errors and verification.

The selection is not based on real-time delivery being impossible. The board can follow using REST for initial/refresh queries and SSE for server-to-client invalidation notifications. SSE should authenticate using the existing bearer contract, isolate subscribers by branch, close on session revocation/expiry, avoid treating automatic heartbeats as user activity, and publish only after transaction commit. With header-based authentication, a browser consumer needs streaming `fetch` or a compatible SSE client rather than unconfigured native `EventSource`.

## Suggested sequence after inventory

1. **Board:** integrate the existing view and a post-commit event channel. Preserve server authorization and pagination/filter correctness; refresh after reconnect. Use the already configured 15-minute warning threshold rather than introducing a second constant.
2. **Cleaning and maintenance:** agree who assigns tasks in the absence of a supervisor role, add task/fault workflows and connect checkout to task creation in the same transaction.
3. **Reservations:** coordinate billing for the deposit and retention, stays for reserved arrival, and scheduled no-show processing with row locks shared by competing room assignments.

This ordering is a dependency-based proposal, not a change to the mandatory scope. All four assigned modules remain required by the project statement.

## Subsequent integration status

The comparison above preserves the original baseline assessment. Inventory was implemented on `feature/inventory-management`; the operational snapshot and SSE channel were subsequently implemented on `feature/live-room-board`. Both branches were merged into `develop` without Git conflicts. The board uses committed-state polling every two seconds per subscribed branch, not write-side application events, so existing and future module writes are detected without adding event publication to each transaction. See [Real-Time Room Board](realtime-room-board.md) for the final contract.

The merged backend passed a selected regression run of **120 checks, zero failures and zero errors** across board integration/HTTP transport, inventory, authentication, user management, branches, pricing and Swagger. The previously documented baseline billing-cleanup and local room-fixture issues are separate from that selected run. All new/local test sources were kept outside the commits.

## Cleaning and maintenance delivery

`feature/housekeeping-maintenance` implements task creation inside the now-existing checkout transaction, balanced automatic assignment, manager supervision/reassignment, housekeeper start/completion, room fault reporting and repair/readiness coordination. It follows the frontend's proposed routes while applying the backend's paginated collection contract. The implementation was refreshed to baseline `cfe5207`; V24 follows the team's V23 demo migration without a Flyway version collision.

See [Cleaning and Maintenance](housekeeping.md) for the final contract and verification: 21 housekeeping/upgrade checks passed; the wider run passed 136 of 141 checks, with 5 pricing fixture errors also reproduced on the clean updated baseline. Frontend array consumers and its `HOUSEKEEPING_CONNECTED` flag still need their owner's integration update.
