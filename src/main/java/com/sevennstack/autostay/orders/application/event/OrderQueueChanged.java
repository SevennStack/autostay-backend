package com.sevennstack.autostay.orders.application.event;

/**
 * Published when an order of a branch is created, advanced by kitchen or cancelled.
 * Listeners act only after commit.
 *
 * @param branchId branch whose orders changed
 * @param orderId order that changed
 * @param status new order status name
 */
public record OrderQueueChanged(int branchId, int orderId, String status) {
}
