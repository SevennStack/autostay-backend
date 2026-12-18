package com.sevennstack.autostay.identity.domain.dto;

import com.sevennstack.autostay.identity.domain.enums.UserSort;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public record UserQuery(String q, String username, Role role, Integer branchId, Integer staffShiftId, Boolean active,
        int page, int size, UserSort sort, boolean ascending) {
    public UserQuery {
        q = q == null || q.isBlank() ? null : q.strip();
        if ((q != null && q.length() > 150)
                || (username != null && !username.matches("[A-Za-z0-9]{4,20}"))
                || (branchId != null && branchId <= 0) || (staffShiftId != null && staffShiftId <= 0)
                || page < 0 || size < 1 || size > 100 || sort == null) {
            throw new InvalidRequestException();
        }
    }

    public long offset() {
        return (long) page * size;
    }
}
