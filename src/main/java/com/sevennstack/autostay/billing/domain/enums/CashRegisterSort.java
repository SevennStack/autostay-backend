package com.sevennstack.autostay.billing.domain.enums;

import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

/** Defines the database fields allowed for sorting cash-register queries. */
public enum CashRegisterSort {
    ID("id"),
    OPENED_AT("openedAt"),
    STATUS("status");

    private final String field;

    CashRegisterSort(String field) {
        this.field = field;
    }

    /** Resolves a public sort field to its allowed enum value.
     *
     * @param field public sort field
     * @return matching sort option
     */
    public static CashRegisterSort fromField(String field) {
        for (CashRegisterSort sort : values()) {
            if (sort.field.equals(field)) {
                return sort;
            }
        }
        throw new InvalidRequestException();
    }
}