package com.sevennstack.autostay.identity.application.model;

public record LoginResult(String token) {
    @Override
    public String toString() {
        return "LoginResult[token=<redacted>]";
    }
}
