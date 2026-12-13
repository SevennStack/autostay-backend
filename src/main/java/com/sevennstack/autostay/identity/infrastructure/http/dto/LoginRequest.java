package com.sevennstack.autostay.identity.infrastructure.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

public record LoginRequest(
        @Schema(description = "Case-sensitive alphanumeric username, 4 to 20 characters.", example = "admin")
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,20}") String username,
        @Schema(description = "Account password. Demo account: admin1234. BCrypt accepts at most 72 UTF-8 bytes.",
                format = "password", example = "admin1234", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank @Size(max = 72) String password) {
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=<redacted>]";
    }
}
