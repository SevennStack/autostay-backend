package com.sevennstack.autostay.billing.domain.repository;

import com.sevennstack.autostay.billing.domain.dto.ChargePaymentTarget;
import com.sevennstack.autostay.billing.domain.dto.PaymentDetails;
import com.sevennstack.autostay.billing.domain.dto.PaymentDraft;
import com.sevennstack.autostay.billing.domain.dto.PaymentMethodDetails;
import com.sevennstack.autostay.billing.domain.dto.ReservationPaymentTarget;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations required to record and void payments. */
public interface PaymentRepository {
    /** Locks a charge and its stay while loading the branch and final amount.
     *
     * @param chargeId charge identifier
     * @return the locked target, if present
     */
    Optional<ChargePaymentTarget> findChargeForUpdate(int chargeId);

    /** Reads charge and stay payment scope without acquiring write locks.
     *
     * @param chargeId charge identifier
     * @return the charge payment target, if present
     */
    Optional<ChargePaymentTarget> findCharge(int chargeId);

    /** Locks a reservation while loading its branch and deposit limit.
     *
     * @param reservationId reservation identifier
     * @return the locked target, if present
     */
    Optional<ReservationPaymentTarget> findReservationForUpdate(int reservationId);

    /** Reads reservation payment scope and deposit without locking the reservation.
     *
     * @param reservationId reservation identifier
     * @return reservation payment target, if present
     */
    Optional<ReservationPaymentTarget> findReservation(int reservationId);

    /** Sums payments that still count against a charge.
     *
     * @param chargeId charge identifier
     * @return amount of non-voided payments
     */
    BigDecimal sumPaymentsForCharge(int chargeId);

    /** Sums payments that still count against a reservation deposit.
     *
     * @param reservationId reservation identifier
     * @return amount of non-voided payments
     */
    BigDecimal sumPaymentsForReservation(int reservationId);

    /** Sums non-voided reservation payments less their recorded refunds without locking rows.
     *
     * @param reservationId reservation identifier
     * @return net amount still held for the reservation
     */
    BigDecimal sumNetPaymentsForReservation(int reservationId);

    /** Locks and lists active payments linked to one reservation in identifier order.
     *
     * @param reservationId reservation identifier
     * @return non-voided deposit payments
     */
    List<PaymentDetails> findActivePaymentsForReservationForUpdate(int reservationId);

    /** Finds a configured payment method by its stable code.
     *
     * @param code payment-method code
     * @return configured method, if present
     */
    Optional<PaymentMethodDetails> findPaymentMethod(String code);

    /** Lists configured payment methods for the checkout selector.
     *
     * @return configured methods ordered by identifier
     */
    List<PaymentMethodDetails> findPaymentMethods();

    /** Inserts a payment and returns its persisted details.
     *
     * @param draft validated payment values
     * @return inserted payment
     */
    PaymentDetails create(PaymentDraft draft);

    /** Loads payment details without locking the row.
     *
     * @param paymentId payment identifier
     * @return payment, if present
     */
    Optional<PaymentDetails> findById(int paymentId);

    /** Locks a payment before changing its void state.
     *
     * @param paymentId payment identifier
     * @return locked payment, if present
     */
    Optional<PaymentDetails> findByIdForUpdate(int paymentId);

    /** Marks a payment voided without deleting its original row.
     *
     * @param paymentId payment identifier
     * @return true when the payment was changed from active to voided
     */
    boolean voidPayment(int paymentId);
}