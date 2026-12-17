package com.sevennstack.autostay.billing.domain.service;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.VisitDiscountResult;
import java.math.BigDecimal;

/** Defines the contract for calculating a monthly visit discount. */
public interface VisitDiscountCalculator {
    /** Calculates a discount over the lodging subtotal when the threshold is met.
     *
     * @param lodgingSubtotal shift price plus overtime, excluding consumption and deposits
     * @param visitCount eligible monthly visits including the current stay
     * @param configuration database-backed discount settings
     * @return the visit count and applicable discount
     */
    VisitDiscountResult calculate(
            BigDecimal lodgingSubtotal, long visitCount, MonthlyVisitDiscountConfiguration configuration);
}