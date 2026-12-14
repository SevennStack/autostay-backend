package com.sevennstack.autostay.rooms.domain.enums;

import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

public enum RoomSort {
    ID("id"), NUMBER("number"), GARAGE_NUMBER("garageNumber"), ROOM_TYPE_ID("roomTypeId"),
    STATUS("status"), STATUS_SINCE("statusSince");

    private final String field;

    RoomSort(String field) {
        this.field = field;
    }

    public static RoomSort fromField(String field) {
        for (RoomSort sort : values()) {
            if (sort.field.equals(field)) return sort;
        }
        throw new InvalidRequestException();
    }
}
