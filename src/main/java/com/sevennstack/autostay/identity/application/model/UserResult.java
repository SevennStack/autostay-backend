package com.sevennstack.autostay.identity.application.model;

import com.sevennstack.autostay.identity.domain.entity.User;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.time.Instant;

public record UserResult(int id, String fullName, String username, Role role, Integer branchId,
        Integer staffShiftId, boolean active, Instant createdAt) {
    public static UserResult from(User user) {
        return new UserResult(user.getId(), user.getFullName(), user.getUsername(), user.getRole(),
                user.getBranchId(), user.getStaffShiftId(), user.isActive(), user.getCreatedAt());
    }
}
