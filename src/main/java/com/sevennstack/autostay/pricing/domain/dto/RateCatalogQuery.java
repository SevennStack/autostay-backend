package com.sevennstack.autostay.pricing.domain.dto;

import com.sevennstack.autostay.pricing.domain.enums.RateKind;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.time.LocalDate;
import java.util.Set;

public record RateCatalogQuery(Integer roomTypeId, Integer stayShiftId, RateKind kind, LocalDate asOfDate,
        int page, int size, String sort, String direction) {
    public RateCatalogQuery {
        if ((roomTypeId != null && roomTypeId <= 0) || (stayShiftId != null && stayShiftId <= 0)
                || page < 0 || size < 1 || size > 100
                || sort == null || !Set.of("id", "roomTypeId", "stayShiftId", "amount", "validFrom").contains(sort)
                || !("ASC".equals(direction) || "DESC".equals(direction))) {
            throw new InvalidRequestException();
        }
    }

    public long offset() {
        return (long) page * size;
    }
}
