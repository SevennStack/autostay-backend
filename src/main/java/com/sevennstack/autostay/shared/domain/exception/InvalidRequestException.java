package com.sevennstack.autostay.shared.domain.exception;

public class InvalidRequestException extends BusinessException {
    public InvalidRequestException() {
        this("invalid_request");
    }

    public InvalidRequestException(String code) {
        super(code);
    }
}
