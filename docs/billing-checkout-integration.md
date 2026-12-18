# Billing, Payments, and Checkout Integration

## Scope

`BillingUseCase.createCharge(...)` remains an internal application call. It loads the stay and historical rate snapshot, calculates lodging and overtime, applies the configured monthly visit discount, and persists an `ISSUED` charge. The discount settings come from `system_configuration`; completed visits are counted by the Guatemala-local month of `stay.check_in_at`, with the current stay counted once. The discount applies only to shift price plus overtime. The final total is:

```text
shift price + overtime + consumption - lodging discount - applied deposit
```

`StaysUseCase` coordinates checkout with the existing billing, payment, cash-register, orders, and rooms application use cases in one Spring transaction. It is exposed as `POST /api/stays/{stayId}/check-out`; the request contains only the payment method code.

## Application contracts

The checkout flow passes an authenticated `AuthenticatedUser` to every internal use case. It does not accept a user ID, checkout timestamp, subtotal, discount, consumption amount, cash-register ID, or deposit amount from the client.

`CreateChargeCommand` contains:

| Field | Required source |
|---|---|
| `stayId` | Locked active stay. Billing loads its customer, timestamps, branch, and historical rates itself. |
| `checkOutAt` | Server `Clock`; never supplied by the browser. |
| `cashRegisterShiftId` | `CashRegisterUseCase.getCurrent(actor)`; Billing verifies that it remains open and belongs to the cashier and stay branch. |
| `consumptionAmount` | `OrdersUseCase.consumptionForCheckout(...)`; only delivered, uncharged orders are included. |
| `appliedDeposit` | Net non-voided reservation payments less recorded refunds, from `PaymentUseCase`; zero for stays without a reservation. |

`BillingUseCase.createCharge(...)` returns the charge ID, simulated `CHG-` receipt number, visit count, pricing/overtime values, consumption, discount, applied deposit, and total. `PaymentUseCase.recordChargePayment(...)` records the remaining amount using the current open register and returns the simulated payment receipt and balance.

## Checkout transaction

1. `StaysUseCase` locks and validates an active stay in the receptionist's branch, generates the checkout instant, and obtains the cashier's current open register.
2. `OrdersUseCase` locks the stay's orders and rejects any non-cancelled order that is not `DELIVERED` or is already linked to a charge. Its total comes from the stored item subtotals, not current catalog prices.
3. If the stay is linked to a fulfilled reservation, `PaymentUseCase` locks its reservation payments and calculates the amount actually retained after refunds. Billing rejects an applied deposit greater than the final account total.
4. Billing creates the charge and Orders associates every non-cancelled order with that charge. If the total is positive, Payments records exactly the outstanding amount; a zero total does not create a fictitious payment.
5. Only after the balance is zero does the stay become `COMPLETED` and the room transition from `OCCUPIED` to `CLEANING`. This does not create cleaning tasks or assign housekeeping staff.
6. Every operation joins the checkout transaction. A failure—including no open register, unresolved orders, unsupported payment method, payment rejection, or invalid stay/branch—rolls back the charge, order links, payment, stay, room, and audit writes.

An already-issued charge is rejected with `charge_already_issued`; checkout must not retry charge creation blindly after an uncertain outcome. Payments in this backend are simulated database records, not external provider transactions, so the same-database transaction can roll back all writes.

## HTTP response

The request contains `paymentMethodCode` only. The response includes the completed stay and checkout time, the authoritative charge breakdown and simulated charge receipt number, the simulated payment receipt number when a payment was needed (otherwise `null`), and a zero balance. Swagger documents the request, response, and failure statuses on the endpoint.

## Boundaries

- `BillingUseCase` does not read orders, calculate reservation deposits, process payments, or change stay/room state; `StaysUseCase` coordinates those responsibilities through typed Java calls, not internal HTTP.
- Product catalog prices are copied into order-item `unit_price` at order creation; checkout uses the persisted item subtotal snapshot.
- Orders may be cancelled only before delivery. Inventory performs the compensating `ENTRY` movement and preserves the original `EXIT`.
- The checkout flow only changes the room to `CLEANING`; housekeeping task creation, assignment, and cleaning workflows remain outside this implementation.