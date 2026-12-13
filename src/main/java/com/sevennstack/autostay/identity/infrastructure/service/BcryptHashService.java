package com.sevennstack.autostay.identity.infrastructure.service;

import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class BcryptHashService implements PasswordHashService {
    private final BCryptPasswordEncoder encoder;
    private final String dummyHash;

    public BcryptHashService(int strength) {
        encoder = new BCryptPasswordEncoder(strength);
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Override
    public String hash(String password) {
        if (password == null || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must contain at least 8 characters and at most 72 UTF-8 bytes");
        }
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String password, String encodedPassword) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72
                && encoder.matches(password, encodedPassword);
    }

    @Override
    public void performDummyCheck(String password) {
        matches(password, dummyHash);
    }
}
