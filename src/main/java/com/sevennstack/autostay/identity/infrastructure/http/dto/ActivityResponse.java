package com.sevennstack.autostay.identity.infrastructure.http.dto;

import java.time.Instant;

public record ActivityResponse(Instant expiresAt) {
}
