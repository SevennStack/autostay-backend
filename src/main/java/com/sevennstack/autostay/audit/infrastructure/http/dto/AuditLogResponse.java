package com.sevennstack.autostay.audit.infrastructure.http.dto;

import java.time.Instant;
import java.util.Map;

public record AuditLogResponse(long id, Instant loggedAt, String userName, String userRole, String operation,
        String tableName, long recordId, Map<String, Object> oldValues, Map<String, Object> newValues) { }
