package com.sevennstack.autostay.identity.infrastructure.http.controller;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import com.sevennstack.autostay.identity.infrastructure.http.dto.ActivityResponse;
import com.sevennstack.autostay.identity.infrastructure.http.dto.LoginRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.LoginResponse;
import com.sevennstack.autostay.identity.infrastructure.http.dto.ChangePasswordRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.UserResponse;
import com.sevennstack.autostay.identity.infrastructure.security.BearerTokenAuthenticationFilter;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Authentication", description = "Login, current user, activity renewal, own password change, and logout.")
public class AuthenticationController {
    private final AuthenticationUseCase authentication;

    public AuthenticationController(AuthenticationUseCase authentication) {
        this.authentication = authentication;
    }

    @PostMapping("/login")
    @Operation(operationId = "login", summary = "Log in",
            description = "Returns an opaque bearer token. Five consecutive failed attempts lock the account for ten minutes.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authenticated; response contains only the token",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request structure or username format",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials, inactive account, or locked account",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        var result = authentication.login(request.username(), request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LoginResponse(result.token()));
    }

    @GetMapping("/me")
    @Operation(operationId = "getCurrentUser", summary = "Get the authenticated user")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current user identity, role, and branch",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, expired, or revoked token; or unavailable account",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
    }

    @PostMapping("/activity")
    @Operation(operationId = "registerActivity", summary = "Register user activity",
            description = "Extends the inactivity deadline. Call on user interaction, not background dashboard polling.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated inactivity deadline",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ActivityResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, expired, or revoked token; or unavailable account",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<ActivityResponse> activity(
            @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        var expiresAt = authentication.registerActivity(BearerTokenAuthenticationFilter.extractToken(header));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ActivityResponse(expiresAt));
    }

    @PostMapping("/password")
    @Operation(operationId = "changeOwnPassword", summary = "Change the authenticated account's own password",
            description = "Available to every authenticated role. Verifies currentPassword and stores a newly salted BCrypt hash. Revokes other sessions atomically, preserves the current token and its existing idle deadline, and resets failed attempts on success. Wrong current passwords count toward the same configured account lock as login. No user ID or role is accepted in the request.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password changed; other sessions revoked", content = @Content),
            @ApiResponse(responseCode = "400", description = "invalid_current_password, password_too_short, password_unchanged or invalid_request (null/blank/over-72-byte password)",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, expired or revoked token, or unavailable account",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<Void> password(
            @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @Valid @RequestBody ChangePasswordRequest request) {
        authentication.changePassword(BearerTokenAuthenticationFilter.extractToken(header), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/logout")
    @Operation(operationId = "logout", summary = "Log out",
            description = "Revokes the current token. Other independently issued tokens remain active.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Token revoked", content = @Content),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, expired, or revoked token; or unavailable account",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        authentication.logout(BearerTokenAuthenticationFilter.extractToken(header));
        return ResponseEntity.noContent().build();
    }

}
