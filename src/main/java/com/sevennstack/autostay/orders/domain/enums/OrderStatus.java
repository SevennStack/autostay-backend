package com.sevennstack.autostay.orders.domain.enums;

/** Tracks the kitchen lifecycle and cancellation state of an order. */
public enum OrderStatus {
    PENDING,
    PREPARING,
    DELIVERED,
    CANCELLED
}