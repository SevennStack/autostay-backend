package com.sevennstack.autostay.billing.infrastructure.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Defines the HTTP request for managerial reopening of a closed register.
 *
 * @param reason required explanation for reopening
 */
public record ReopenCashRegisterRequest(@NotBlank @Size(max = 500) String reason) {
}