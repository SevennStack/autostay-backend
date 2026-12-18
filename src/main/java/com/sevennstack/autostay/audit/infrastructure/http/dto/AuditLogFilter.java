package com.sevennstack.autostay.audit.infrastructure.http.dto;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record AuditLogFilter(String tableName, String operation, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Long recordId, Integer page, Integer size) {
    public int pageValue() { return page == null ? 0 : Math.max(page, 0); }
    public int sizeValue() { return size == null ? 20 : Math.min(Math.max(size, 1), 100); }
}
