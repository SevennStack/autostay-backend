package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds one immutable managerial reopening event.
 *
 * @param id reopening identifier
 * @param managerId manager who reopened the register
 * @param managerName full name of the manager
 * @param reopenedAt server timestamp when it was reopened
 * @param reason recorded explanation
 * @param previousDifference difference from the preceding close
 */
public record CashRegisterReopeningDetails(int id, int managerId, String managerName, Instant reopenedAt,
        String reason, BigDecimal previousDifference) {
}