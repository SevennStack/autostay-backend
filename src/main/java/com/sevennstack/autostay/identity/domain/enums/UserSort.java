package com.sevennstack.autostay.identity.domain.enums;

import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public enum UserSort {
    ID, FULL_NAME, USERNAME, ROLE, BRANCH_ID, STAFF_SHIFT_ID, ACTIVE, CREATED_AT;

    public static UserSort fromField(String field) {
        return switch (field) {
            case "id" -> ID;
            case "fullName" -> FULL_NAME;
            case "username" -> USERNAME;
            case "role" -> ROLE;
            case "branchId" -> BRANCH_ID;
            case "staffShiftId" -> STAFF_SHIFT_ID;
            case "active" -> ACTIVE;
            case "createdAt" -> CREATED_AT;
            default -> throw new InvalidRequestException();
        };
    }
}
