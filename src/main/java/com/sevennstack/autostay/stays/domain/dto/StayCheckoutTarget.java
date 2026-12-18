package com.sevennstack.autostay.stays.domain.dto;

import com.sevennstack.autostay.stays.domain.enums.StayStatus;

/** Holds the locked stay identity and scope required to coordinate checkout. */
public record StayCheckoutTarget(int stayId, int roomId, int branchId,
        Integer reservationId, StayStatus status) {
}