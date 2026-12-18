package com.sevennstack.autostay.billing.domain.repository;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargeDraft;
import com.sevennstack.autostay.billing.domain.dto.ChargeQuery;
import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.billing.domain.dto.ChargeStayContext;
import com.sevennstack.autostay.billing.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;
import java.util.Optional;

/** Defines database operations required by monthly visit billing rules. */
public interface BillingRepository {
    /** Loads the monthly visit discount settings without applying fallback values.
     *
     * @return configured threshold and discount percentage
     * @throws InvalidSystemConfigurationException if a setting is missing or invalid
     */
    MonthlyVisitDiscountConfiguration findMonthlyVisitDiscountConfiguration();

    /** Counts other completed stays for the customer within a half-open check-in interval.
     *
     * @param customerId customer whose completed stays are counted
     * @param monthStart inclusive start of the local month as an instant
     * @param monthEnd exclusive end of the local month as an instant
     * @param excludedStayId current stay, which the caller counts exactly once
     * @return number of matching completed stays
     */
    long countCompletedStays(int customerId, Instant monthStart, Instant monthEnd, int excludedStayId);

    /** Locks and loads the historical pricing context for a stay.
     *
     * @param stayId stay identifier
     * @return the stay context, if it exists
     */
    Optional<ChargeStayContext> findStayForCharge(int stayId);

    /** Loads the historical price context for a read-only checkout preview without locking the stay.
     *
     * @param stayId stay identifier
     * @return the stay context, if it exists
     */
    Optional<ChargeStayContext> findStayForPreview(int stayId);

    /** Locks an open cash register shift assigned to the actor and branch.
     *
     * @param cashRegisterShiftId cash register shift identifier
     * @param userId authenticated cashier identifier
     * @param branchId stay branch identifier
     * @return whether the matching register shift is open
     */
    boolean lockOpenCashRegisterShift(int cashRegisterShiftId, int userId, int branchId);

    /** Checks whether the stay already has an issued charge.
     *
     * @param stayId stay identifier
     * @param branchId authenticated receptionist's branch
     * @return whether an issued charge exists
     */
    boolean hasIssuedCharge(int stayId, int branchId);

    /** Loads the existing issued charge for a stay within its branch and locks the charge row.
     *
     * @param stayId stay identifier
     * @param branchId authenticated receptionist's branch
     * @return existing charge, if one is active
     */
    Optional<ChargeResult> findIssuedChargeForStay(int stayId, int branchId);

    /** Persists the calculated charge breakdown.
     *
     * @param draft validated charge values
     * @param visitCount eligible monthly visits including the current stay
     * @return the stored charge and its breakdown
     */
    ChargeResult saveCharge(ChargeDraft draft, long visitCount);

    /** Lists charges visible in a branch and, optionally, one register.
     *
     * @param branchId owning branch
     * @param cashRegisterShiftId optional register scope for reception
     * @param query filters and page options
     * @return matching charge history
     */
    PageResult<ChargeDetails> findCharges(int branchId, Integer cashRegisterShiftId, ChargeQuery query);

    /** Finds one charge only within the actor's branch and optional register scope.
     *
     * @param chargeId charge identifier
     * @param branchId owning branch
     * @param cashRegisterShiftId optional register scope for reception
     * @return matching charge, if visible
     */
    Optional<ChargeDetails> findCharge(int chargeId, int branchId, Integer cashRegisterShiftId);
}