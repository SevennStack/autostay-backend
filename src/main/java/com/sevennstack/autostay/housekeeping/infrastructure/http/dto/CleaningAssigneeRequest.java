package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CleaningAssigneeRequest(@NotNull @Positive Integer housekeeperId) {
}
