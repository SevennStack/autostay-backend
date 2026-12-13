package com.sevennstack.autostay.identity.domain.exception;

public class AuthenticationFailedException extends RuntimeException {
    public AuthenticationFailedException() {
        super("invalid_credentials");
    }
}
