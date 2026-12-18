package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.housekeeping.domain.enums.HousekeepingDirection;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.util.Set;

public record HousekeepingListQuery(String q, int page, int size, String sort, HousekeepingDirection direction) {
    public HousekeepingListQuery {
        q = q == null || q.isBlank() ? null : q.strip();
        if (page < 0 || size < 1 || size > 100 || sort == null || direction == null
                || (q != null && q.length() > 100)) throw new InvalidRequestException();
    }

    public void requireSort(Set<String> allowed) {
        if (!allowed.contains(sort)) throw new InvalidRequestException();
    }

    public long offset() { return (long) page * size; }
}
