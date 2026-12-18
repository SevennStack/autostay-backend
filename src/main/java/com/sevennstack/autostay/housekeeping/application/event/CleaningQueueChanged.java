package com.sevennstack.autostay.housekeeping.application.event;

/**
 * Published when the cleaning queue of a branch changes. Listeners act only after commit.
 *
 * @param branchId branch whose tasks changed
 * @param assignedHousekeeperId housekeeper who just received a task, or null when nobody did
 */
public record CleaningQueueChanged(int branchId, Integer assignedHousekeeperId) {
}
