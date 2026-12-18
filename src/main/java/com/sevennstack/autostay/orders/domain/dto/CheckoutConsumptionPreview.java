package com.sevennstack.autostay.orders.domain.dto;

import java.math.BigDecimal;
import java.util.List;

/** Summarizes deliverable consumption and kitchen orders for checkout preview.
 *
 * @param consumptionAmount total of delivered, uncharged orders
 * @param consumptionLines historical order lines included in the total
 * @param pendingOrders count of orders not yet delivered
 */
public record CheckoutConsumptionPreview(BigDecimal consumptionAmount,
        List<CheckoutConsumptionLine> consumptionLines, int pendingOrders) {
    /** Keeps preview lines immutable for callers. */
    public CheckoutConsumptionPreview {
        consumptionLines = List.copyOf(consumptionLines);
    }
}