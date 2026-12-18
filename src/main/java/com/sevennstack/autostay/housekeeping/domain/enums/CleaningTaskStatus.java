package com.sevennstack.autostay.housekeeping.domain.enums;

public enum CleaningTaskStatus {
    PENDING, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED;

    public boolean isOpen() {
        return this == PENDING || this == ASSIGNED || this == IN_PROGRESS;
    }
}
