package com.sevennstack.autostay.rooms.application.model;

import java.time.Instant;

/** Holds a pending reservation and its derived informational expiration time.
 *
 * @param id reservation identifier
 * @param expectedArrivalAt agreed arrival timestamp
 * @param expiresAt deadline after the configured no-show grace period
 */
public record BoardReservationResult(int id, Instant expectedArrivalAt, Instant expiresAt) {
}