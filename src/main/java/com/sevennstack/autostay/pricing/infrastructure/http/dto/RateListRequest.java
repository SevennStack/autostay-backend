package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.RateCatalogQuery;
import com.sevennstack.autostay.pricing.domain.enums.RateKind;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record RateListRequest(
        @Positive Integer roomTypeId,
        @Positive Integer stayShiftId,
        RateKind kind,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @Schema(description = "Effective date, yyyy-MM-dd; defaults to today (UTC)") LocalDate asOfDate,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(defaultValue = "roomTypeId", allowableValues = {"id", "roomTypeId", "stayShiftId", "amount", "validFrom"}) String sort,
        @Schema(defaultValue = "ASC", allowableValues = {"ASC", "DESC"}) String direction) {
    public RateCatalogQuery toQuery() {
        return new RateCatalogQuery(roomTypeId, stayShiftId, kind, asOfDate,
                page == null ? 0 : page, size == null ? 20 : size,
                sort == null ? "roomTypeId" : sort, direction == null ? "ASC" : direction);
    }
}
