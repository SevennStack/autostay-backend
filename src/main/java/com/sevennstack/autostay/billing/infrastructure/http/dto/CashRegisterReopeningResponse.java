package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterReopeningDetails;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes one managerial reopening event in a register response.
 *
 * @param id reopening identifier
 * @param managerId manager who reopened the register
 * @param managerName full name of the manager
 * @param reopenedAt server timestamp when it was reopened
 * @param reason recorded explanation
 * @param previousDifference difference from the preceding close
 */
public record CashRegisterReopeningResponse(int id, int managerId, String managerName, Instant reopenedAt,
        String reason, BigDecimal previousDifference) {
    /** Converts a reopening history record into its HTTP representation.
     *
     * @param details persisted reopening data
     * @return reopening response
     */
    public static CashRegisterReopeningResponse from(CashRegisterReopeningDetails details) {
        return new CashRegisterReopeningResponse(details.id(), details.managerId(), details.managerName(),
                details.reopenedAt(), details.reason(), details.previousDifference());
    }
}