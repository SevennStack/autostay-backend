package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import jakarta.validation.constraints.Size;

public record CompleteCleaningRequest(@Size(max = 300) String notes) {
}
