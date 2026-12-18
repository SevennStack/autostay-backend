package com.sevennstack.autostay.stays.domain.dto;

/** Represents a customer and the identifiers already linked to that record.
 *
 * @param id customer identifier
 * @param licensePlate registered vehicle plate, when available
 * @param anonymousCode registered anonymous code, when available
 */
public record CustomerIdentity(int id, String licensePlate, String anonymousCode) {
}