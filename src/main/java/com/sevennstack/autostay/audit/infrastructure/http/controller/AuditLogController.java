package com.sevennstack.autostay.audit.infrastructure.http.controller;

import com.sevennstack.autostay.audit.infrastructure.db.DbAuditLogRepository;
import com.sevennstack.autostay.audit.infrastructure.http.dto.AuditLogFilter;
import com.sevennstack.autostay.audit.infrastructure.http.dto.AuditLogResponse;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit-log")
public class AuditLogController {
    private final DbAuditLogRepository repository;
    public AuditLogController(DbAuditLogRepository repository) { this.repository = repository; }

    @GetMapping
    public PageResponse<AuditLogResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
            @ModelAttribute AuditLogFilter filter) {
        return PageResponse.from(repository.findAll(filter.tableName(), filter.operation(), filter.from(), filter.to(),
                filter.recordId(), filter.pageValue(), filter.sizeValue()));
    }
}
