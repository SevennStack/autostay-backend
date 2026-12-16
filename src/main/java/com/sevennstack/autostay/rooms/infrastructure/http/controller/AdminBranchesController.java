package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.BranchesUseCase;
import com.sevennstack.autostay.rooms.domain.dto.Branch;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BranchListRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BranchRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/branches")
@Tag(name = "Branch administration", description = "Administrator-only branch management")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "branch_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "branch_name_taken or branch_in_use", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminBranchesController {
    private final BranchesUseCase branchesUseCase;

    public AdminBranchesController(BranchesUseCase branchesUseCase) {
        this.branchesUseCase = branchesUseCase;
    }

    @GetMapping
    @Operation(operationId = "listAdminBranches", summary = "Find all branches with filtering and pagination",
            description = "Only collection queries accept filters and pagination. q is a literal case-insensitive name substring. Defaults: page=0, size=20 (1-100), sort=name (id or name), direction=ASC. Ties use id. Out-of-range pages return empty content with real totals.")
    @ApiResponse(responseCode = "200", description = "Filtered branch page", useReturnTypeSchema = true)
    public PageResponse<Branch> findAll(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject BranchListRequest request) {
        return PageResponse.from(branchesUseCase.findAll(actor, request.toQuery()));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getAdminBranch", summary = "Find a branch by id")
    @ApiResponse(responseCode = "200", description = "Branch details", useReturnTypeSchema = true)
    public Branch findById(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        return branchesUseCase.findById(actor, id);
    }

    @PostMapping
    @Operation(operationId = "createBranch", summary = "Create a branch",
            description = "Name, address and phone are required; surrounding whitespace is stripped. Names are unique and case-sensitive.")
    @ApiResponse(responseCode = "201", description = "Created branch", content = @Content(schema = @Schema(implementation = Branch.class)))
    public ResponseEntity<Branch> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody BranchRequest request) {
        Branch branch = branchesUseCase.create(actor, request.name(), request.address(), request.phone());
        return ResponseEntity.created(URI.create("/api/admin/branches/" + branch.id())).body(branch);
    }

    @PutMapping("/{id}")
    @Operation(operationId = "updateBranch", summary = "Replace branch name, address and phone")
    @ApiResponse(responseCode = "200", description = "Updated branch", useReturnTypeSchema = true)
    public Branch update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody BranchRequest request) {
        return branchesUseCase.update(actor, id, request.name(), request.address(), request.phone());
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "deleteBranch", summary = "Delete an unreferenced branch",
            description = "Physical deletion; branches referenced by users, rooms or other records return 409 branch_in_use. No related records are deleted.")
    @ApiResponse(responseCode = "204", description = "Branch deleted", content = @Content)
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        branchesUseCase.delete(actor, id);
        return ResponseEntity.noContent().build();
    }
}
