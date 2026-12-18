package com.sevennstack.autostay.reservations.domain.dto;

import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Holds reservation details and the derived arrival deadline returned to authorized branch users.
 *
 * @param id reservation identifier
 * @param branchId owning branch
 * @param roomId reserved room identifier
 * @param roomNumber display number of the reserved room
 * @param roomType display name of the room type
 * @param customerId resolved customer identifier
 * @param licensePlate customer's vehicle plate, when present
 * @param anonymousCode customer's anonymous identifier, when present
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
 * @param expiresAt expected arrival deadline after the configured no-show grace period
 */
public record ReservationDetails(int id, int branchId, int roomId, String roomNumber, String roomType,
        int customerId, String licensePlate, String anonymousCode, int stayShiftId, String stayShiftCode,
        int userId, Instant createdAt, Instant expectedArrivalAt, BigDecimal estimatedAmount,
        BigDecimal depositPercentage, BigDecimal depositAmount, ReservationStatus status,
        boolean depositRetained, Instant closedAt, Instant expiresAt) {
    /** Returns the same reservation details with its configured arrival deadline.
     *
     * @param deadline expected arrival expiration timestamp
     * @return reservation details including the deadline
     */
    public ReservationDetails withExpiresAt(Instant deadline) {
        return new ReservationDetails(id, branchId, roomId, roomNumber, roomType, customerId,
                licensePlate, anonymousCode, stayShiftId, stayShiftCode, userId, createdAt,
                expectedArrivalAt, estimatedAmount, depositPercentage, depositAmount, status,
                depositRetained, closedAt, deadline);
    }
}