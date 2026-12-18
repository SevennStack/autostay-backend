package com.sevennstack.autostay.reservations.domain.repository;

import com.sevennstack.autostay.reservations.domain.dto.ReservationCommand;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.dto.ReservationQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations for reservation records. */
public interface ReservationRepository {
    /** Creates a pending reservation using server-resolved financial values.
     *
     * @param command requested reservation details
     * @param customerId resolved customer identifier
     * @param userId creating receptionist
     * @param estimatedAmount server-calculated estimate
     * @param depositPercentage configured deposit percentage
     * @param depositAmount calculated deposit
     * @param createdAt server timestamp
     * @return new reservation identifier
     */
    int create(ReservationCommand command, int customerId, int userId, BigDecimal estimatedAmount,
            BigDecimal depositPercentage, BigDecimal depositAmount, Instant createdAt);

    /** Finds reservation details by identifier.
     *
     * @param id reservation identifier
     * @return reservation, if present
     */
    Optional<ReservationDetails> findById(int id);

    /** Locks a reservation before changing its lifecycle or coordinating a refund.
     *
     * @param id reservation identifier
     * @return locked reservation, if present
     */
    Optional<ReservationDetails> findByIdForUpdate(int id);

    /** Cancels a pending reservation and stores its deposit-retention decision.
     *
     * @param id reservation identifier
     * @param depositRetained whether any collected deposit remains retained
     * @param closedAt server cancellation timestamp
     * @return true when the pending reservation was cancelled
     */
    boolean cancel(int id, boolean depositRetained, Instant closedAt);

    /** Marks a pending reservation fulfilled after its linked stay is persisted.
     *
     * @param id reservation identifier
     * @param closedAt server check-in timestamp
     * @return true when the pending reservation was fulfilled
     */
    boolean fulfill(int id, Instant closedAt);

    /** Lists pending reservations whose expected arrival is before an effective cutoff.
     *
     * @param expectedArrivalCutoff arrival cutoff after applying the grace period
     * @param limit maximum candidates returned in one batch
     * @return candidate reservation identifiers in deadline order
     */
    List<Integer> findExpiredPendingIds(Instant expectedArrivalCutoff, int limit);

    /** Marks a pending reservation as a no-show after its room has been released.
     *
     * @param id reservation identifier
     * @param depositRetained whether any collected deposit remains retained
     * @param closedAt server processing timestamp
     * @return true when the pending reservation was marked as a no-show
     */
    boolean markNoShow(int id, boolean depositRetained, Instant closedAt);

    /** Searches reservations belonging to one branch.
     *
     * @param branchId authorized branch identifier
     * @param query requested status and page
     * @return matching reservation page
     */
    PageResult<ReservationDetails> findByBranch(int branchId, ReservationQuery query);
}