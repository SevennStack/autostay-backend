# Review of Frontend Backend-Pending Lists — December 18, 2026

Sources reviewed: the local coordination files `pendientes-donavin.md` and `pendientes-backend.md`, the original project statement, frontend API contracts/services, and the backend code on `feature/housekeeping-maintenance`. The coordination files are input; they were not overwritten. “Implemented” below means present in this branch, not a claim that unpublished work is already available on remote `develop`.

## Integration update

The feature was subsequently merged into `develop` after pulling remote base `55e27e3`. That newer base already includes the team's stay-shift/payment-method catalogs, reservation quotes and enriched responses, branch stock in the product catalog, improved order responses and charge history/receipt lookups. The ownership/status table below preserves the earlier review snapshot and must not be read as claiming those newly integrated endpoints are still absent.

The combined code compiled and passed **142 directed integration checks, with 0 failures and 0 errors**, including cleaning/repair readiness, adjustments, password changes, branch-manager demo access, migrations, authentication, users and real HTTP board streaming. Automatic merges in the shared security, inventory and rooms files were reviewed; no manual Git conflicts were produced. Local test files remain outside the merge commit.

Frontend can consume the integrated housekeeping, adjustment and password contracts documented in this folder, retaining paginated `content` handling and authoritative `roomStatus` decisions. Enable the corresponding connection flags when using the real backend.

## Donavin's assigned items

| Pending item | Result in this branch | Integration detail |
|---|---|---|
| Housekeeper task list/start/completion, rooms, report creation and own reports | Implemented by `4c5849e`; rechecked | Existing frontend routes/fields are retained. Lists return standard paginated `content`. Only the assigned housekeeper can complete a task. |
| Manager task list, workforce, assignment, fault list and repair transitions | Implemented by `4c5849e`; rechecked | Manager must have an assigned branch; task/repair completion reconciles real room readiness, not unconditional availability. |
| Task creation and least-loaded automatic assignment inside checkout | Implemented by `4c5849e`; rechecked | One transaction includes payment, stay/room completion and cleaning task. No staff means PENDING. |
| Physical inventory adjustment and `categoryName` | Implemented in `fix(inventory)` | `POST /api/admin/inventory/{branchId}/{productId}/adjustments` records a signed ADJUSTMENT with a required note; no negative stock. Every balance response includes its category label. |
| Own-password change | Implemented in `fix(identity)` | `POST /api/auth/password`, all roles, 204; current-password validation, configured lockout and atomic revocation of other sessions. The current token keeps its original deadline. |
| Demo manager account needed to exercise branch supervision | Corrected by V25 | V23 provides a global manager without a branch. V25 adds branch-assigned demo managers while preserving existing accounts and reusing the existing demo hash. |

The statement mentions a supervisor but defines five roles; the branch manager performs this responsibility, matching the frontend proposal. RN-03 also requires that a repair never bypass unfinished cleaning. A completed cleaning task can still return MAINTENANCE for an unresolved fault, and a resolved fault can retain MAINTENANCE/CLEANING for an open task. The returned `roomStatus` is authoritative.

Contracts and examples:

- [Cleaning and Maintenance](housekeeping.md)
- [Inventory](inventory.md)
- [Own Password Change](password-change.md)
- Updated `docs/postman/AutoStay.postman_collection.json`

Frontend owners must adopt paginated housekeeping responses and enable `HOUSEKEEPING_CONNECTED`, `ADJUSTMENTS_CONNECTED` and `PASSWORD_CONNECTED` after integration, with global mocks disabled. Product catalog endpoints already exist; the product service's connection flag is a frontend integration item. All application changes in this review are backend-only.

## General list — observed status and ownership

The general list also assigns work to Marco, Vicente and Jorge. Their remaining items are recorded here so they are not mistakenly marked done when Donavin's work is integrated.

| General-list item | Observed backend status |
|---|---|
| Marco: seven report/ranking endpoints under `/api/reports/**` | Pending; reporting Java packages are still placeholders. The existing operational board is not module 9's report API. |
| Marco: minimum demo branches, rooms, types and garages | V23 supplies three branches and 36 rooms across the three required types with garages; fresh-database checks passed. |
| Marco: branch product inventory and operational users | V23 provides products/inventory and reception/housekeeping/kitchen per branch. V25 adds branch managers for supervision. The literal “every role per branch” checklist is still partial: administrator remains a global account assigned to Central, not separate administrator accounts in branches 2/3. The original statement does not require separate administrators per branch. |
| Vicente: `GET /api/audit-log` | Pending; audit triggers/table already exist, but no public audit controller is implemented. |
| Jorge: `GET /api/stay-shifts` | Pending. Existing `/api/staff-shifts` describes personnel shifts and is not the purchased-stay catalog. |
| Jorge: `GET /api/payment-methods` | Pending; persisted methods and payment registration exist, but no requested public method-catalog route. |
| Jorge: `GET /api/stays/{id}/checkout-preview` | Pending; checkout already performs authoritative calculation/payment, but no requested preview endpoint. |
| Jorge: `POST /api/reservations/quote` | Pending; reservation lifecycle/configuration exist. The generic pricing quote is not the full reservation-deposit quote contract. |
| Jorge: charge list and receipt lookup | Pending; payment registration/voiding exist, but the requested GET `/api/charges` and detail routes do not. |
| Jorge: administrator settings GET/PUT | Pending; typed configuration reading exists internally, without the requested editing API. |
| Jorge: reservation `plate`, `roomType`, `expiresAt` | Pending in `ReservationResponse`; operational board reservation data is a separate representation. |
| Jorge: order `roomNumber`, catalog `stock`, kitchen delivery `lowStockAlerts` | Pending in the current order/product responses. Category data in stock balances does not supply these fields. |
| Jorge: cash-summary method breakdown, cashier name and reopening history | Pending in the current cash summary/register responses. Cash totals/refunds and reopening operations already exist, but those extra response fields are absent. |
| All: team-board Done states and group announcements | Coordination after integration; no team-board or group update is claimed by these code commits. |

## Verification and rollout status

Latest relevant local test reports contain **142 successful checks** across nine classes: inventory 26, own-password change 12, housekeeping 20, housekeeping upgrade 1, demo data/supervision 3, existing authentication 28, account administration 35, board integration 16 and real HTTP streaming 1. Checks use disposable PostgreSQL 18.7. The initial own-password fixture reset conflicted with the unrelated reservation scheduler under its advanced test clock; that test now isolates the scheduler, and its final run passed.

The selected auth/board regression command passed 92 checks:

```bash
./mvnw -q -Dtest=PasswordChangeIntegrationTests,AuthenticationIntegrationTests,UserManagementIntegrationTests,RoomBoardIntegrationTests,RoomBoardTransportTests test
```

Inventory and housekeeping checks also cover negative/fractional counts, required notes, integer overflow, alerts, concurrent updates, rollback, ownership, branch isolation, cleaning/repair races and real demo manager access. The new migrations apply from an empty database; the dedicated V24 upgrade test stays targeted to V24 rather than unintentionally running subsequent demo-account migrations.

The previously documented pricing fixture failures with V23 demo stays remain separate; this is not a claim that the complete historical test suite is green. All test sources remain local and are excluded from commits. Implementation and handoff documentation are committed on the same feature branch using module-scoped fix messages.
