package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.BranchesUseCase;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BranchSummaryResponse;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BranchListRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Branches", description = "Branch queries; independent from room persistence and ready for branch management.")
@SecurityRequirement(name = "bearerAuth")
public class BranchesController {
    private final BranchesUseCase branchesUseCase;

    public BranchesController(BranchesUseCase branchesUseCase) {
        this.branchesUseCase = branchesUseCase;
    }

    @GetMapping("/api/branches")
    @Operation(operationId = "listBranches", summary = "Search and paginate accessible branches",
            description = "Defaults: page=0, size=20 (maximum 100), sort=name, direction=ASC. Receptionists only see their own branch; managers and administrators see all branches. Name search is a literal case-insensitive substring. Totals are scoped by permissions and filters.")
    @ApiResponse(responseCode = "200", description = "Page of accessible branches", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public PageResponse<BranchSummaryResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject BranchListRequest request) {
        return PageResponse.from(branchesUseCase.list(actor, request.toQuery()).map(BranchSummaryResponse::from));
    }
}
