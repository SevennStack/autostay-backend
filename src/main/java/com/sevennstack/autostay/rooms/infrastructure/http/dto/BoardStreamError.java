package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import java.time.Instant;

public record BoardStreamError(String code, Instant serverTime) {
}
