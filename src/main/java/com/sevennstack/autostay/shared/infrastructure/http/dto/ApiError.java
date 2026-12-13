package com.sevennstack.autostay.shared.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ApiError(@Schema(description = "Machine-readable error code", example = "unauthorized") String code) {
}
