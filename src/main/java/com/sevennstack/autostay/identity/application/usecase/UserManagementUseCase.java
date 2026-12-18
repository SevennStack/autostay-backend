package com.sevennstack.autostay.identity.application.usecase;

import com.sevennstack.autostay.identity.application.model.UserResult;
import com.sevennstack.autostay.identity.domain.dto.UserQuery;
import com.sevennstack.autostay.identity.domain.entity.User;
import com.sevennstack.autostay.identity.domain.repository.UserRepository;
import com.sevennstack.autostay.identity.domain.repository.TokenCredentialRepository;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.rooms.application.usecase.BranchesUseCase;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserManagementUseCase {
    private final UserRepository userRepository;
    private final TokenCredentialRepository tokenCredentialRepository;
    private final PasswordHashService passwordHashService;
    private final BranchesUseCase branchesUseCase;
    private final Clock clock;

    public UserManagementUseCase(UserRepository userRepository, TokenCredentialRepository tokenCredentialRepository,
            PasswordHashService passwordHashService, BranchesUseCase branchesUseCase, Clock clock) {
        this.userRepository = userRepository;
        this.tokenCredentialRepository = tokenCredentialRepository;
        this.passwordHashService = passwordHashService;
        this.branchesUseCase = branchesUseCase;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<UserResult> list(AuthenticatedUser actor, UserQuery query) {
        requireAdministrator(actor);
        return userRepository.search(query).map(UserResult::from);
    }

    public UserResult get(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        return UserResult.from(find(id, false));
    }

    @Transactional
    public UserResult create(AuthenticatedUser actor, String fullName, String username, String password,
            Role role, Integer branchId, Integer staffShiftId) {
        requireAdministrator(actor);
        validateProfile(actor, fullName, username, role, branchId, staffShiftId);
        validatePassword(password);
        User user = new User(0, fullName.strip(), username, passwordHashService.hash(password),
                role, branchId, staffShiftId, true, 0, null, clock.instant());
        int id = userRepository.create(user);
        return UserResult.from(find(id, false));
    }

    @Transactional
    public UserResult update(AuthenticatedUser actor, int id, String fullName, String username,
            Role role, Integer branchId, Integer staffShiftId, String password) {
        requireAdministrator(actor);
        validateProfile(actor, fullName, username, role, branchId, staffShiftId);
        if (password != null) validatePassword(password);
        User user = find(id, true);
        if (id == actor.userId() && role != Role.ADMINISTRATOR) {
            throw new ConflictException("cannot_change_own_role");
        }
        boolean revokeSessions = password != null || !username.equals(user.getUsername())
                || role != user.getRole() || !Objects.equals(branchId, user.getBranchId());
        user.updateProfile(fullName.strip(), username, role, branchId, staffShiftId);
        if (password != null) user.changePassword(passwordHashService.hash(password));
        userRepository.saveProfile(user);
        if (revokeSessions) tokenCredentialRepository.revokeAllForUser(id, clock.instant());
        return UserResult.from(user);
    }

    @Transactional
    public UserResult setActive(AuthenticatedUser actor, int id, boolean active) {
        requireAdministrator(actor);
        User user = find(id, true);
        if (id == actor.userId() && !active) throw new ConflictException("cannot_deactivate_self");
        user.setActive(active);
        userRepository.saveProfile(user);
        if (!active) tokenCredentialRepository.revokeAllForUser(id, clock.instant());
        return UserResult.from(user);
    }

    private User find(int id, boolean lock) {
        if (id <= 0) throw new InvalidRequestException();
        return (lock ? userRepository.findByIdForUpdate(id) : userRepository.findById(id))
                .orElseThrow(() -> new ResourceNotFoundException("user_not_found"));
    }

    private void validateProfile(AuthenticatedUser actor, String fullName, String username, Role role, Integer branchId,
            Integer staffShiftId) {
        if (fullName == null || fullName.isBlank() || fullName.length() > 150
                || username == null || !username.matches("[A-Za-z0-9]{4,20}") || role == null
                || (branchId != null && branchId <= 0)) throw new InvalidRequestException();
        if (branchId != null) branchesUseCase.get(actor, branchId);
        if (staffShiftId != null) {
            // Only branch staff works a fixed shift; administrators and managers do not.
            if (staffShiftId <= 0 || role == Role.ADMINISTRATOR || role == Role.MANAGER) {
                throw new InvalidRequestException();
            }
            if (!userRepository.staffShiftExists(staffShiftId)) {
                throw new ResourceNotFoundException("staff_shift_not_found");
            }
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) throw new InvalidRequestException();
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }
}
