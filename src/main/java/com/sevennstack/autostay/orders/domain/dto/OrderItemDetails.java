package com.sevennstack.autostay.orders.domain.dto;

import java.math.BigDecimal;

/** Represents a persisted order line with its historical unit price and subtotal. */
public record OrderItemDetails(int id, int productId, String productName, int quantity,
        BigDecimal unitPrice, BigDecimal subtotal) {
}