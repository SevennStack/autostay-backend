package com.sevennstack.autostay.identity.application.usecase;

import com.sevennstack.autostay.identity.domain.dto.HousekeeperDetails;
import com.sevennstack.autostay.identity.domain.repository.HousekeepingStaffRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HousekeepingStaffUseCase {
    private final HousekeepingStaffRepository housekeepingStaffRepository;

    public HousekeepingStaffUseCase(HousekeepingStaffRepository housekeepingStaffRepository) {
        this.housekeepingStaffRepository = housekeepingStaffRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<HousekeeperDetails> leastLoadedForAssignment(AuthenticatedUser actor) {
        requireBranchActor(actor, Role.RECEPTIONIST);
        return housekeepingStaffRepository.leastLoadedForShare(actor.branchId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public HousekeeperDetails requireAssignable(AuthenticatedUser actor, int userId) {
        requireBranchActor(actor, Role.MANAGER);
        if (userId <= 0) throw new InvalidRequestException();
        return housekeepingStaffRepository.findActiveForShare(actor.branchId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("housekeeper_not_found"));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<HousekeeperDetails> list(AuthenticatedUser actor, String q, int page, int size, String sort, boolean ascending) {
        requireBranchActor(actor, Role.MANAGER);
        q = q == null || q.isBlank() ? null : q.strip();
        if (page < 0 || size < 1 || size > 100 || sort == null || !Set.of("id", "fullName", "openTasks").contains(sort)
                || (q != null && q.length() > 100)) throw new InvalidRequestException();
        return housekeepingStaffRepository.search(actor.branchId(), q, page, size, sort, ascending);
    }

    private void requireBranchActor(AuthenticatedUser actor, Role role) {
        if (actor == null || actor.role() != role || actor.branchId() == null || actor.branchId() <= 0) {
            throw new ForbiddenException();
        }
    }

    /** Finds a free housekeeper of the branch for the cleaning queue; the caller holds the branch assignment lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<HousekeeperDetails> freeForQueue(int branchId) {
        return housekeepingStaffRepository.freeForShare(branchId);
    }
}
