package com.sevennstack.autostay.stays.domain.dto;

/** Carries the payment-method choice for checkout; amounts and time remain backend-owned. */
public record CheckOutCommand(String paymentMethodCode) {
}