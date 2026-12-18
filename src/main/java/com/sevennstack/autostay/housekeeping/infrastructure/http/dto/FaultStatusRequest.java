package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FaultStatusRequest(@NotNull FaultStatus status, @Size(max = 500) String resolutionNotes) {
}
