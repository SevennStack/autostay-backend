package com.sevennstack.autostay.identity.infrastructure.config;

import com.sevennstack.autostay.identity.domain.service.TokenService;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.identity.domain.dto.AuthenticationPolicy;
import com.sevennstack.autostay.identity.infrastructure.service.BcryptHashService;
import com.sevennstack.autostay.identity.infrastructure.service.SecureTokenService;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class IdentityConfiguration {
    @Bean
    public Clock authenticationClock() {
        return Clock.systemUTC();
    }

    @Bean
    public AuthenticationPolicy authenticationPolicy(
            @Value("${app.security.max-failed-attempts}") int maxFailedAttempts,
            @Value("${app.security.lock-duration}") Duration lockDuration,
            @Value("${app.security.idle-timeout}") Duration idleTimeout) {
        return new AuthenticationPolicy(maxFailedAttempts, lockDuration, idleTimeout);
    }

    @Bean
    public PasswordHashService passwordHashService(@Value("${app.security.bcrypt-strength}") int strength) {
        return new BcryptHashService(strength);
    }

    @Bean
    public TokenService tokenService() {
        return new SecureTokenService();
    }

}
