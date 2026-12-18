package com.sevennstack.autostay.billing.domain.service;

/** Defines a generator for simulated refund references. */
public interface RefundReferenceGenerator {
    /** Generates a unique reference for one refund movement.
     *
     * @return simulated refund reference
     */
    String generate();
}