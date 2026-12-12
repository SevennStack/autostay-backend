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
    private final UserRepository users;
    private final TokenCredentialRepository credentials;
    private final PasswordHashService passwords;
    private final TokenService tokens;
    private final AuthenticationPolicy policy;
    private final Clock clock;

    public AuthenticationUseCase(UserRepository users, TokenCredentialRepository credentials, PasswordHashService passwords, TokenService tokens, AuthenticationPolicy policy, Clock clock) {
        this.users = users;
        this.credentials = credentials;
        this.passwords = passwords;
        this.tokens = tokens;
        this.policy = policy;
        this.clock = clock;
    }

    // A rejected login must still persist its failed-attempt counter and lock deadline.
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResult login(String username, String password) {
        var account = users.findByUsernameForUpdate(username);
        if (account.isEmpty()) {
            passwords.performDummyCheck(password);
            throw new AuthenticationFailedException();
        }
        User user = account.get();
        // Read time after acquiring the row lock, not before waiting for it.
        Instant now = clock.instant();
        if (!user.isActive() || user.isLockedAt(now)) {
            passwords.performDummyCheck(password);
            throw new AuthenticationFailedException();
        }
        if (!passwords.matches(password, user.getPasswordHash())) {
            user.recordFailure(now, policy);
            users.saveLoginState(user);
            throw new AuthenticationFailedException();
        }
        user.resetFailures();
        users.saveLoginState(user);
        String token = tokens.generate();
        Instant expiresAt = now.plus(policy.idleTimeout());
        credentials.create(user.getId(), tokens.digest(token), now, expiresAt);
        return new LoginResult(token);
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser authenticate(String token) {
        TokenCredential credential = credentials.findByHash(tokens.digest(token)).orElseThrow(AuthenticationFailedException::new);
        return validate(credential, clock.instant());
    }

    @Transactional
    public Instant registerActivity(String token) {
        TokenCredential credential = credentials.findByHashForUpdate(tokens.digest(token)).orElseThrow(AuthenticationFailedException::new);
        Instant now = clock.instant();
        validate(credential, now);
        Instant expiresAt = now.plus(policy.idleTimeout());
        credentials.updateActivity(credential.getId(), now, expiresAt);
        return expiresAt;
    }

    @Transactional
    public void logout(String token) {
        credentials.revoke(tokens.digest(token), clock.instant());
    }

    private AuthenticatedUser validate(TokenCredential credential, Instant now) {
        if (!credential.isValidAt(now)) {
            throw new AuthenticationFailedException();
        }
        User user = users.findById(credential.getUserId())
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
