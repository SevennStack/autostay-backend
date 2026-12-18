package com.sevennstack.autostay.stays.application.model;

import com.sevennstack.autostay.billing.domain.dto.ChargePreview;
import com.sevennstack.autostay.orders.domain.dto.CheckoutConsumptionPreview;

/** Combines authoritative billing and order data for the read-only checkout preview.
 *
 * @param charge calculated charge data
 * @param consumption delivered items and pending kitchen orders
 */
public record StayCheckoutPreview(ChargePreview charge, CheckoutConsumptionPreview consumption) {
}