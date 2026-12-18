package com.sevennstack.autostay.billing.domain.repository;

import com.sevennstack.autostay.billing.domain.dto.RefundDetails;
import com.sevennstack.autostay.billing.domain.dto.RefundDraft;
import java.math.BigDecimal;
import java.util.Optional;

/** Defines persistence operations for immutable refund movements. */
public interface RefundRepository {
    /** Sums refund movements already recorded against an original payment.
     *
     * @param paymentId original payment identifier
     * @return amount already returned
     */
    BigDecimal sumRefundsForPayment(int paymentId);

    /** Persists a refund movement without altering its original payment.
     *
     * @param draft validated refund values
     * @return persisted refund movement
     */
    RefundDetails create(RefundDraft draft);

    /** Finds a refund by identifier after insertion.
     *
     * @param id refund identifier
     * @return refund, if present
     */
    Optional<RefundDetails> findById(int id);
}