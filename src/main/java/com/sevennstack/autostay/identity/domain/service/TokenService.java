package com.sevennstack.autostay.identity.domain.service;

public interface TokenService {
    String generate();
    String digest(String token);
}
