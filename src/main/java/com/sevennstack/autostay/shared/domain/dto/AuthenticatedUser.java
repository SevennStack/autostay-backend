package com.sevennstack.autostay.shared.domain.dto;

import com.sevennstack.autostay.shared.domain.enums.Role;

public record AuthenticatedUser(int userId, String username, Role role, Integer branchId) {
}
