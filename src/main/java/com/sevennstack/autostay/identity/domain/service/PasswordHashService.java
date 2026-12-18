package com.sevennstack.autostay.identity.domain.service;

public interface PasswordHashService {
    String hash(String password);
    boolean matches(String password, String encodedPassword);
    void performDummyCheck(String password);
}
