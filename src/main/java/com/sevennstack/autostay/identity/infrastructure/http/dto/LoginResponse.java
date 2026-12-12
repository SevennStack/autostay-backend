package com.sevennstack.autostay.identity.infrastructure.http.dto;

public record LoginResponse(String token) {
    @Override
    public String toString() {
        return "LoginResponse[token=<redacted>]";
    }
}
