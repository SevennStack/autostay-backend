package com.sevennstack.autostay.reporting.infrastructure.http.dto;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record ReportFilter(Integer branchId, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    public LocalDate start() { return from == null ? LocalDate.of(1970, 1, 1) : from; }
    public LocalDate end() { return to == null ? LocalDate.now() : to; }
}
