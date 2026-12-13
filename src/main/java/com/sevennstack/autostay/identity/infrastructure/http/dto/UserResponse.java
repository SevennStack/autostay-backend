package com.sevennstack.autostay.identity.infrastructure.http.dto;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;

public record UserResponse(int userId, String username, String role, Integer branchId) {
    public static UserResponse from(AuthenticatedUser user) {
        return new UserResponse(user.userId(), user.username(), user.role().name(), user.branchId());
    }
}
