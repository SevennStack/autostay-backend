package com.sevennstack.autostay.rooms.domain.enums;

import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public enum BranchSort {
    ID, NAME;

    public static BranchSort fromField(String field) {
        return switch (field) {
            case "id" -> ID;
            case "name" -> NAME;
            default -> throw new InvalidRequestException();
        };
    }
}
