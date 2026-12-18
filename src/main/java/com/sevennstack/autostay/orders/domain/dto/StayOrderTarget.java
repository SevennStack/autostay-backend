package com.sevennstack.autostay.orders.domain.dto;

/** Exposes the branch and operational state needed to scope an order to a stay. */
public record StayOrderTarget(int id, int branchId, String status) {
}