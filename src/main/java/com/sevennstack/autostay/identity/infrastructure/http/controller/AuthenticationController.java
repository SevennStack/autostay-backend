package com.sevennstack.autostay.identity.infrastructure.http.controller;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import com.sevennstack.autostay.identity.infrastructure.http.dto.ActivityResponse;
import com.sevennstack.autostay.identity.infrastructure.http.dto.LoginRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.LoginResponse;
import com.sevennstack.autostay.identity.infrastructure.http.dto.UserResponse;
import com.sevennstack.autostay.identity.infrastructure.security.BearerTokenAuthenticationFilter;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private final AuthenticationUseCase authentication;

    public AuthenticationController(AuthenticationUseCase authentication) {
        this.authentication = authentication;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        var result = authentication.login(request.username(), request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LoginResponse(result.token()));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
    }

    @PostMapping("/activity")
    public ResponseEntity<ActivityResponse> activity(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        var expiresAt = authentication.registerActivity(BearerTokenAuthenticationFilter.extractToken(header));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ActivityResponse(expiresAt));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        authentication.logout(BearerTokenAuthenticationFilter.extractToken(header));
        return ResponseEntity.noContent().build();
    }

}
