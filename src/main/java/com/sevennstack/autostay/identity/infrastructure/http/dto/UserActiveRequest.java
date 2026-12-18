package com.sevennstack.autostay.identity.infrastructure.http.dto;

import jakarta.validation.constraints.NotNull;

public record UserActiveRequest(@NotNull Boolean active) {
}
