package com.sevennstack.autostay.rooms.domain.dto;

import com.sevennstack.autostay.rooms.domain.enums.RoomSort;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.rooms.domain.enums.SortDirection;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public record RoomQuery(Integer branchId, Integer roomTypeId, RoomStatus status, Boolean active,
        String q, int page, int size, RoomSort sort, SortDirection direction) {
    public RoomQuery {
        q = q == null || q.isBlank() ? null : q.strip();
        if ((branchId != null && branchId <= 0) || (roomTypeId != null && roomTypeId <= 0)
                || page < 0 || size < 1 || size > 100 || sort == null || direction == null
                || (q != null && !q.matches("[A-Za-z0-9-]{1,10}"))) {
            throw new InvalidRequestException();
        }
    }

    public RoomQuery scopedTo(int branchId, boolean admin) {
        if (!admin && Boolean.FALSE.equals(active)) throw new InvalidRequestException();
        return new RoomQuery(branchId, roomTypeId, status, admin ? active : Boolean.TRUE, q, page, size, sort, direction);
    }

    public long offset() {
        return (long) page * size;
    }
}
