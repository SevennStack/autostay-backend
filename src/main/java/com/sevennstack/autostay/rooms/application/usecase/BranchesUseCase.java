package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.domain.dto.Branch;
import com.sevennstack.autostay.rooms.domain.dto.BranchQuery;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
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

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Branch> findAll(AuthenticatedUser actor, BranchQuery query) {
        requireAdministrator(actor);
        return branchRepository.search(query);
    }

    @Transactional(readOnly = true)
    public Branch findById(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        return branchRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("branch_not_found"));
    }

    @Transactional
    public Branch create(AuthenticatedUser actor, String name, String address, String phone) {
        requireAdministrator(actor);
        validate(name, address, phone);
        return branchRepository.create(name.strip(), address.strip(), phone.strip());
    }

    @Transactional
    public Branch update(AuthenticatedUser actor, int id, String name, String address, String phone) {
        requireAdministrator(actor);
        validate(name, address, phone);
        return branchRepository.update(id, name.strip(), address.strip(), phone.strip())
                .orElseThrow(() -> new ResourceNotFoundException("branch_not_found"));
    }

    @Transactional
    public void delete(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        if (!branchRepository.delete(id)) throw new ResourceNotFoundException("branch_not_found");
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }

    private void validate(String name, String address, String phone) {
        if (name == null || name.isBlank() || name.length() > 100
                || address == null || address.isBlank() || address.length() > 200
                || phone == null || phone.isBlank() || phone.length() > 20) {
            throw new InvalidRequestException();
        }
    }
}
