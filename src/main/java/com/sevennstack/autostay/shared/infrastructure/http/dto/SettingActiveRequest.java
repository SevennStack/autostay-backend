package com.sevennstack.autostay.shared.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Carries the requested active state of a rule. */
public record SettingActiveRequest(
        @NotNull @Schema(example = "false") Boolean active) {
}
