package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.CheckoutConsumptionLine;
import java.math.BigDecimal;

/** Exposes one delivered, uncharged consumption line in the checkout preview.
 *
 * @param orderId source order identifier
 * @param name product name
 * @param quantity ordered quantity
 * @param subtotal historical line subtotal
 */
public record CheckoutConsumptionLineResponse(int orderId, String name, int quantity, BigDecimal subtotal) {
    /** Converts an order-domain line into its HTTP representation.
     *
     * @param line historical order line
     * @return response payload
     */
    public static CheckoutConsumptionLineResponse from(CheckoutConsumptionLine line) {
        return new CheckoutConsumptionLineResponse(line.orderId(), line.name(), line.quantity(), line.subtotal());
    }
}