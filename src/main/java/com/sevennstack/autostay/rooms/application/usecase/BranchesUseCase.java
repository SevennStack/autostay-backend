package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.domain.dto.Branch;
import com.sevennstack.autostay.rooms.domain.dto.BranchQuery;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BranchesUseCase {
    private final BranchRepository branchRepository;

    public BranchesUseCase(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @Transactional(readOnly = true)
    public Branch get(AuthenticatedUser actor, int id) {
        requireReader(actor);
        if (actor.role() == Role.RECEPTIONIST && !Integer.valueOf(id).equals(actor.branchId())) {
            throw new ForbiddenException();
        }
        return branchRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("branch_not_found"));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Branch> list(AuthenticatedUser actor, BranchQuery query) {
        requireReader(actor);
        Integer branchId = null;
        if (actor.role() == Role.RECEPTIONIST) {
            if (actor.branchId() == null) throw new ForbiddenException();
            branchId = actor.branchId();
        }
        return branchRepository.search(new BranchQuery(branchId, query.q(), query.page(), query.size(),
                query.sort(), query.direction()));
    }

    private void requireReader(AuthenticatedUser actor) {
        if (actor == null || (actor.role() != Role.ADMINISTRATOR && actor.role() != Role.MANAGER
                && actor.role() != Role.RECEPTIONIST)) throw new ForbiddenException();
    }
}
