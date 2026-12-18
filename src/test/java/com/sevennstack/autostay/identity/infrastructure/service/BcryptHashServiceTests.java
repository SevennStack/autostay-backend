package com.sevennstack.autostay.identity.infrastructure.service;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BcryptHashServiceTests {
    private final BcryptHashService hasher = new BcryptHashService(4);

    @Test
    void passwordsAreSaltedAndVerifiable() {
        String password = UUID.randomUUID().toString();
        String first = hasher.hash(password);
        String second = hasher.hash(password);
        assertThat(first).isNotEqualTo(second).isNotEqualTo(password);
        assertThat(hasher.matches(password, first)).isTrue();
        assertThat(hasher.matches(password + "wrong", first)).isFalse();
    }

    @Test
    void shortPasswordsAreRejectedWhenCreatingHashes() {
        assertThatThrownBy(() -> hasher.hash("short")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bcryptByteLimitIsCheckedBeforeHashingOrComparing() {
        String password = "x".repeat(72);
        String hash = hasher.hash(password);
        assertThat(hasher.matches(password, hash)).isTrue();
        assertThat(hasher.matches(password + "x", hash)).isFalse();
        assertThatThrownBy(() -> hasher.hash("é".repeat(37))).isInstanceOf(IllegalArgumentException.class);
    }
}
