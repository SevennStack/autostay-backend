package com.sevennstack.autostay.shared.domain.exception;

import lombok.Getter;

@Getter
public abstract class BusinessException extends RuntimeException {
    private final String code;

    protected BusinessException(String code) {
        super(code);
        this.code = code;
    }
}
