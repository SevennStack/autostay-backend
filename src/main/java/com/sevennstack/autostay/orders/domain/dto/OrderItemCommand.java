package com.sevennstack.autostay.orders.domain.dto;

/** Describes a product quantity requested for a new order. */
public record OrderItemCommand(int productId, int quantity) {
}