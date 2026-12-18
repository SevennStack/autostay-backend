package com.sevennstack.autostay.stays.domain.dto;

/** Supplies customer identifiers to the stay module for shared identity resolution.
 *
 * @param licensePlate optional vehicle plate
 * @param anonymousCode optional anonymous customer code
 */
public record CustomerIdentityCommand(String licensePlate, String anonymousCode) {
}