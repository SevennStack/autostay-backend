package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.Garage;
import java.util.List;
import java.util.Optional;

/** Persistence contract for the per-branch garage catalog. */
public interface GarageRepository {
    List<Garage> findByBranch(int branchId);

    Optional<Garage> findById(int id);

    Optional<Garage> findByCode(int branchId, String code);

    Garage create(int branchId, String code, String description);

    Optional<Garage> update(int id, String description, boolean active);
}
