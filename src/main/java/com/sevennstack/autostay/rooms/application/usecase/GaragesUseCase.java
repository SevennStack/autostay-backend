package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.domain.dto.Garage;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.rooms.domain.repository.GarageRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrator catalog of garages per branch; rooms pick their private garage from it. */
@Service
@Transactional(readOnly = true)
public class GaragesUseCase {
    private static final int MAX_DESCRIPTION = 120;

    private final GarageRepository garageRepository;
    private final BranchRepository branchRepository;

    public GaragesUseCase(GarageRepository garageRepository, BranchRepository branchRepository) {
        this.garageRepository = garageRepository;
        this.branchRepository = branchRepository;
    }

    /** Lists every garage of a branch, with the room that uses it. */
    public List<Garage> list(AuthenticatedUser actor, int branchId) {
        requireAdministrator(actor);
        requireBranch(branchId);
        return garageRepository.findByBranch(branchId);
    }

    /** Registers a free garage in the branch catalog. */
    @Transactional
    public Garage create(AuthenticatedUser actor, int branchId, String code, String description) {
        requireAdministrator(actor);
        requireBranch(branchId);
        requireCode(code);
        return garageRepository.create(branchId, code, cleanDescription(description));
    }

    /** Edits the description or retires a garage; a garage in use by an active room cannot be retired. */
    @Transactional
    public Garage update(AuthenticatedUser actor, int id, String description, boolean active) {
        requireAdministrator(actor);
        Garage garage = garageRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("garage_not_found"));
        if (!active && garage.roomId() != null) throw new ConflictException("garage_in_use");
        return garageRepository.update(id, cleanDescription(description), active)
                .orElseThrow(() -> new ResourceNotFoundException("garage_not_found"));
    }

    /**
     * Rooms may only use active garages of their own branch catalog.
     *
     * @throws InvalidRequestException invalid_garage when the code is not an active garage of the branch
     */
    public void requireUsable(int branchId, String code) {
        var garage = garageRepository.findByCode(branchId, code);
        if (garage.isEmpty() || !garage.get().active()) throw new InvalidRequestException("invalid_garage");
    }

    private String cleanDescription(String description) {
        if (description == null || description.isBlank()) return null;
        String trimmed = description.trim();
        if (trimmed.length() > MAX_DESCRIPTION) throw new InvalidRequestException();
        return trimmed;
    }

    private void requireBranch(int branchId) {
        if (branchId <= 0 || branchRepository.findById(branchId).isEmpty()) {
            throw new ResourceNotFoundException("branch_not_found");
        }
    }

    private void requireCode(String value) {
        if (value == null || !value.matches("[A-Za-z0-9-]{1,10}")) throw new InvalidRequestException();
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }
}
