package com.sevennstack.autostay.orders.domain.dto;

import java.math.BigDecimal;

/** Represents one uncharged delivered-order line in a checkout preview.
 *
 * @param orderId source order identifier
 * @param name product name
 * @param quantity ordered quantity
 * @param subtotal historical line subtotal
 */
public record CheckoutConsumptionLine(int orderId, String name, int quantity, BigDecimal subtotal) {
}