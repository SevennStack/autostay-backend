package com.sevennstack.autostay.reservations.domain.dto;

import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Holds the persisted reservation details returned to authorized branch users.
 *
 * @param id reservation identifier
 * @param branchId owning branch
 * @param roomId reserved room identifier
 * @param roomNumber display number of the reserved room
 * @param customerId resolved customer identifier
 * @param stayShiftId selected stay schedule
 * @param stayShiftCode selected stay schedule code
 * @param userId receptionist who created the reservation
 * @param createdAt creation timestamp
 * @param expectedArrivalAt agreed arrival timestamp
 * @param estimatedAmount server-calculated stay estimate
 * @param depositPercentage configured deposit percentage
 * @param depositAmount required deposit amount
 * @param status current lifecycle status
 * @param depositRetained whether the deposit is retained
 * @param closedAt lifecycle completion timestamp, when present
 */
public record ReservationDetails(int id, int branchId, int roomId, String roomNumber, int customerId,
        int stayShiftId, String stayShiftCode, int userId, Instant createdAt, Instant expectedArrivalAt,
        BigDecimal estimatedAmount, BigDecimal depositPercentage, BigDecimal depositAmount,
        ReservationStatus status, boolean depositRetained, Instant closedAt) {
}