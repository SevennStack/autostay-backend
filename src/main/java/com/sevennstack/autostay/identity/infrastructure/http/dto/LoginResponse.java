package com.sevennstack.autostay.identity.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
        @Schema(description = "Opaque token to send in the Authorization header using the Bearer scheme.") String token) {
    @Override
    public String toString() {
        return "LoginResponse[token=<redacted>]";
    }
}
