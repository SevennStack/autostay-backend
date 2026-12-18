package com.sevennstack.autostay.identity.infrastructure.http.controller;

import com.sevennstack.autostay.identity.application.usecase.UserManagementUseCase;
import com.sevennstack.autostay.identity.infrastructure.http.dto.AdminUserResponse;
import com.sevennstack.autostay.identity.infrastructure.http.dto.CreateUserRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.UpdateUserRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.UserActiveRequest;
import com.sevennstack.autostay.identity.infrastructure.http.dto.UserListRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "User administration", description = "Administrator-only user CRUD. Deletion is logical and credentials are never returned.")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "user_not_found, branch_not_found or staff_shift_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "username_taken, cannot_deactivate_self or cannot_change_own_role", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminUsersController {
    private final UserManagementUseCase userManagementUseCase;

    public AdminUsersController(UserManagementUseCase userManagementUseCase) {
        this.userManagementUseCase = userManagementUseCase;
    }

    @GetMapping
    @Operation(operationId = "listUsers", summary = "Filter, sort and paginate users",
            description = "All filters combine with AND; q matches fullName OR username. Defaults: page=0, size=20 (maximum 100), sort=username, direction=ASC. Includes inactive users unless active is specified. Ties use id in the same direction, nulls sort last. Out-of-range pages return empty content with real totals.")
    @ApiResponse(responseCode = "200", description = "Page of safe user profiles", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<AdminUserResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject UserListRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                PageResponse.from(userManagementUseCase.list(actor, request.toQuery()).map(AdminUserResponse::from)));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getUser", summary = "Get a user by ID", description = "No filters or pagination; returns one safe profile.")
    @ApiResponse(responseCode = "200", description = "User profile", useReturnTypeSchema = true)
    public ResponseEntity<AdminUserResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable @Positive int id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(AdminUserResponse.from(userManagementUseCase.get(actor, id)));
    }

    @PostMapping
    @Operation(operationId = "createUser", summary = "Create an active user",
            description = "Password is BCrypt hashed. Username is case-sensitive, alphanumeric, 4–20 characters. Role uses its Spanish name. Branch may be null or an existing ID. Staff shift may be null or an existing ID, and only Recepcionista, Camarera and Cocina can have one.")
    @ApiResponse(responseCode = "201", description = "User created", content = @Content(schema = @Schema(implementation = AdminUserResponse.class)))
    public ResponseEntity<AdminUserResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateUserRequest request) {
        var user = userManagementUseCase.create(actor, request.fullName(), request.username(), request.password(),
                Role.fromName(request.role()), request.branchId(), request.staffShiftId());
        return ResponseEntity.created(URI.create("/api/admin/users/" + user.id()))
                .cacheControl(CacheControl.noStore()).body(AdminUserResponse.from(user));
    }

    @PutMapping("/{id}")
    @Operation(operationId = "updateUser", summary = "Update a user's profile and optionally replace the password",
            description = "fullName, username and role are required. Null/omitted branchId clears the branch and null/omitted staffShiftId clears the staff shift. Null/omitted password keeps it unchanged. Username, role, branch or password changes revoke all target sessions; password replacement also clears login failures/lock. Administrators cannot change their own role.")
    @ApiResponse(responseCode = "200", description = "Updated profile", useReturnTypeSchema = true)
    public ResponseEntity<AdminUserResponse> update(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable @Positive int id,
            @Valid @RequestBody UpdateUserRequest request) {
        var user = userManagementUseCase.update(actor, id, request.fullName(), request.username(),
                Role.fromName(request.role()), request.branchId(), request.staffShiftId(), request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(AdminUserResponse.from(user));
    }

    @PatchMapping("/{id}/active")
    @Operation(operationId = "setUserActive", summary = "Activate or deactivate a user",
            description = "Deactivation revokes all sessions. Reactivation requires a fresh login; it does not clear a temporary login lock. Administrators cannot deactivate themselves.")
    @ApiResponse(responseCode = "200", description = "Updated profile", useReturnTypeSchema = true)
    public ResponseEntity<AdminUserResponse> active(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable @Positive int id,
            @Valid @RequestBody UserActiveRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(AdminUserResponse.from(userManagementUseCase.setActive(actor, id, request.active())));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "deleteUser", summary = "Logically delete a user",
            description = "Equivalent to active=false. Preserves the account and operational history, revokes all sessions and keeps the username reserved. Repeated deletion is idempotent.")
    @ApiResponse(responseCode = "204", description = "User deactivated", content = @Content)
    public ResponseEntity<Void> delete(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable @Positive int id) {
        userManagementUseCase.setActive(actor, id, false);
        return ResponseEntity.noContent().build();
    }
}
