package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReportFaultRequest(@NotNull @Positive Integer roomId, @NotNull FaultPriority priority,
        @NotBlank @Size(max = 500) String description) {
}
