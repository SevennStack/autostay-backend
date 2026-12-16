package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.Branch;

public record BranchSummaryResponse(int id, String name) {
    public static BranchSummaryResponse from(Branch branch) {
        return new BranchSummaryResponse(branch.id(), branch.name());
    }
}
