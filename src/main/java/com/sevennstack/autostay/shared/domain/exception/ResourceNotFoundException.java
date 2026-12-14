package com.sevennstack.autostay.shared.domain.exception;

public class ResourceNotFoundException extends BusinessException {
    public ResourceNotFoundException(String code) {
        super(code);
    }
}
