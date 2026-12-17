package com.sevennstack.autostay.billing.domain.service;

/** Defines the contract for generating a unique simulated receipt number. */
public interface ReceiptNumberGenerator {
    /** Generates a receipt number in the configured format.
     *
     * @return receipt identifier
     */
    String generate();
}