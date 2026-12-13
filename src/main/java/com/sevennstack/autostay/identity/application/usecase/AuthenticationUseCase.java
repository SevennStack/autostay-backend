package com.sevennstack.autostay.identity.application.usecase;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.identity.application.model.LoginResult;
import com.sevennstack.autostay.identity.domain.exception.AuthenticationFailedException;
import com.sevennstack.autostay.identity.domain.service.TokenService;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.identity.domain.repository.TokenCredentialRepository;
import com.sevennstack.autostay.identity.domain.repository.UserRepository;
import com.sevennstack.autostay.identity.domain.dto.AuthenticationPolicy;
import com.sevennstack.autostay.identity.domain.entity.TokenCredential;
import com.sevennstack.autostay.identity.domain.entity.User;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationUseCase {
    private final UserRepository userRepository;
    private final TokenCredentialRepository tokenCredentialRepository;
    private final PasswordHashService passwordHashService;
    private final TokenService tokenService;
    private final AuthenticationPolicy authenticationPolicy;
    private final Clock clock;

    public AuthenticationUseCase(UserRepository userRepository, TokenCredentialRepository tokenCredentialRepository, PasswordHashService passwordHashService, TokenService tokenService, AuthenticationPolicy authenticationPolicy, Clock clock) {
        this.userRepository = userRepository;
        this.tokenCredentialRepository = tokenCredentialRepository;
        this.passwordHashService = passwordHashService;
        this.tokenService = tokenService;
        this.authenticationPolicy = authenticationPolicy;
        this.clock = clock;
    }

    // A rejected login must still persist its failed-attempt counter and lock deadline.
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResult login(String username, String password) {
        var account = userRepository.findByUsernameForUpdate(username);
        if (account.isEmpty()) {
            passwordHashService.performDummyCheck(password);
            throw new AuthenticationFailedException();
        }
        User user = account.get();
        // Read time after acquiring the row lock, not before waiting for it.
        Instant now = clock.instant();
        if (!user.isActive() || user.isLockedAt(now)) {
            passwordHashService.performDummyCheck(password);
            throw new AuthenticationFailedException();
        }
        if (!passwordHashService.matches(password, user.getPasswordHash())) {
            user.recordFailure(now, authenticationPolicy);
            userRepository.saveLoginState(user);
            throw new AuthenticationFailedException();
        }
        user.resetFailures();
        userRepository.saveLoginState(user);
        String token = tokenService.generate();
        Instant expiresAt = now.plus(authenticationPolicy.idleTimeout());
        tokenCredentialRepository.create(user.getId(), tokenService.digest(token), now, expiresAt);
        return new LoginResult(token);
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser authenticate(String token) {
        TokenCredential credential = tokenCredentialRepository.findByHash(tokenService.digest(token)).orElseThrow(AuthenticationFailedException::new);
        return validate(credential, clock.instant());
    }

    @Transactional
    public Instant registerActivity(String token) {
        TokenCredential credential = tokenCredentialRepository.findByHashForUpdate(tokenService.digest(token)).orElseThrow(AuthenticationFailedException::new);
        Instant now = clock.instant();
        validate(credential, now);
        Instant expiresAt = now.plus(authenticationPolicy.idleTimeout());
        tokenCredentialRepository.updateActivity(credential.getId(), now, expiresAt);
        return expiresAt;
    }

    @Transactional
    public void logout(String token) {
        tokenCredentialRepository.revoke(tokenService.digest(token), clock.instant());
    }

    private AuthenticatedUser validate(TokenCredential credential, Instant now) {
        if (!credential.isValidAt(now)) {
            throw new AuthenticationFailedException();
        }
        User user = userRepository.findById(credential.getUserId())
                .orElseThrow(AuthenticationFailedException::new);
        if (!user.isActive() || user.isLockedAt(now)) {
            throw new AuthenticationFailedException();
        }
        return toAuthenticatedUser(user);
    }

    private AuthenticatedUser toAuthenticatedUser(User user) {
        return new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole(), user.getBranchId());
    }
}
