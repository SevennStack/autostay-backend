package com.sevennstack.autostay.pricing.domain.dto;

import com.sevennstack.autostay.pricing.domain.enums.RateKind;
import java.math.BigDecimal;
import java.time.LocalDate;

public record RateCatalogEntry(int id, RateKind kind, int roomTypeId, String roomType,
        Integer stayShiftId, String stayShiftCode, String stayShift, BigDecimal amount,
        LocalDate validFrom, LocalDate validUntil) {
}
