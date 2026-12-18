package com.sevennstack.autostay.rooms.domain.dto;

/**
 * Garage of the branch catalog.
 *
 * @param id garage identifier
 * @param branchId owning branch
 * @param code label shown to staff and customers, unique per branch
 * @param description optional note (location, size)
 * @param active false when retired from the catalog
 * @param roomId active room that uses it, or null when free
 * @param roomNumber number of that room, or null when free
 */
public record Garage(int id, int branchId, String code, String description, boolean active, Integer roomId,
        String roomNumber) {
}
