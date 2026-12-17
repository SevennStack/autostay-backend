# Billing and Checkout Integration

## Scope

`BillingUseCase.createCharge(...)` is an internal application call for Backend A's checkout flow. It is not an HTTP endpoint and does not complete the stay, change the room status, or process payment.

The billing operation loads the stay and historical rate snapshot from the database, calculates the final lodging price, applies the configured monthly visit discount, and inserts one `ISSUED` row in `charge`. The discount settings come from `system_configuration`; completed visits are counted by the Guatemala-local month of `stay.check_in_at`, with the current stay added once. The discount applies only to shift price plus overtime. The final total is:

```text
shift price + overtime + consumption - lodging discount - applied deposit
```

## Application contract

Inject `BillingUseCase` into the checkout application use case and call it with a typed command and the authenticated actor:

```java
ChargeResult createCharge(CreateChargeCommand command, AuthenticatedUser actor)
```

`CreateChargeCommand` contains:

| Field | Required source |
|---|---|
| `stayId` | Stay identifier loaded by the backend checkout flow. Billing loads its customer, timestamps, branch, and historical rates itself. |
| `checkOutAt` | Server-generated checkout instant; do not accept it from the browser. |
| `cashRegisterShiftId` | Open register shift selected by the backend; Billing verifies it is open, belongs to the authenticated cashier, and matches the stay branch. |
| `consumptionAmount` | Authoritative total from the backend orders/consumption component. Never use an amount sent by the frontend. |
| `appliedDeposit` | Authoritative available deposit from the backend reservation/payment component. Never use an amount sent by the frontend. |

`actor` must be the authenticated `AuthenticatedUser`, not a user ID or role copied from a request body. This checkout operation currently allows a branch-assigned `RECEPTIONIST` only.

The result `ChargeResult` includes the database charge ID, receipt number, visit count, pricing and overtime values, consumption, discount, applied deposit, and total. Receipt numbers use `CHG-` followed by 16 uppercase hexadecimal characters.

## Checkout order

1. In the checkout flow, load and lock the active stay, validate pending orders, and obtain an open cash-register shift.
2. Resolve consumption and deposit amounts from trusted backend-owned components. Those providers, as well as Java payment and cash-register use cases, are not currently implemented in this branch. **Do not call Billing with placeholder zeroes or values from the client; keep final checkout blocked until the amounts are authoritative.**
3. Call `BillingUseCase.createCharge(...)` and use the returned `chargeId`, receipt number, and total for the payment flow.
4. Confirm payment through the payment-owning use case. Only after payment succeeds should the checkout flow save `check_out_at`, change the stay to `COMPLETED`, and move the room to cleaning.
5. If any step fails before the checkout transaction commits, propagate the failure so the transaction rolls back. Billing joins an existing Spring transaction when called through its application bean. For an external payment provider, use the payment module's compensation/reconciliation strategy; a database rollback cannot undo a payment already accepted externally.

An already-issued charge is rejected with `charge_already_issued`; do not retry charge creation blindly after an uncertain payment result. The payment/checkout owners must reconcile the existing charge and payment outcome.

## Illustrative call

This example shows the call boundary only; the checkout and payment types are placeholders for their owning modules and are not implemented here.

```java
@Transactional
public ChargeResult createFinalCheckoutCharge(CheckoutContext context, AuthenticatedUser actor) {
    CreateChargeCommand command = new CreateChargeCommand(
            context.stayId(),
            clock.instant(),
            context.cashRegisterShiftId(),
            context.authoritativeConsumptionAmount(),
            context.authoritativeDepositToApply());

    return billingUseCase.createCharge(command, actor);
}
```

The real checkout use case must validate and obtain `CheckoutContext` from backend services before invoking Billing. It remains responsible for confirming payment and applying the stay/room state transition after successful payment.

## Current boundaries

- No HTTP endpoint or frontend contract is added for charge creation.
- Billing does not read pending orders, calculate deposits, process payments, or change checkout state.
- Consumption and deposit values are internal-call inputs until their backend providers are implemented; they must not be forwarded from an untrusted client.
- `charge` persistence and a same-database caller transaction are covered by integration tests. Cross-system payment atomicity is not provided by Billing.