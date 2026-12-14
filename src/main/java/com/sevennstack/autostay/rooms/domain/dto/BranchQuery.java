package com.sevennstack.autostay.rooms.domain.dto;

import com.sevennstack.autostay.rooms.domain.enums.BranchSort;
import com.sevennstack.autostay.rooms.domain.enums.SortDirection;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public record BranchQuery(Integer branchId, String q, int page, int size, BranchSort sort, SortDirection direction) {
    public BranchQuery {
        q = q == null || q.isBlank() ? null : q.strip();
        if ((branchId != null && branchId <= 0) || page < 0 || size < 1 || size > 100
                || sort == null || direction == null || (q != null && q.length() > 100)) {
            throw new InvalidRequestException();
        }
    }

    public long offset() {
        return (long) page * size;
    }
}
