package com.sevennstack.autostay.identity.infrastructure.http.dto;

import java.time.Instant;
import io.swagger.v3.oas.annotations.media.Schema;

public record ActivityResponse(
        @Schema(description = "Renewed inactivity deadline in UTC", example = "2026-12-01T12:30:00Z") Instant expiresAt) {
}
