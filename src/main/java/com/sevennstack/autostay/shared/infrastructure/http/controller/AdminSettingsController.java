package com.sevennstack.autostay.shared.infrastructure.http.controller;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import com.sevennstack.autostay.shared.application.usecase.AdminSettingsUseCase;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.AdminSettingResponse;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes read-only global settings for system administrators. */
@RestController
@RequestMapping("/api/admin/settings")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "System settings", description = "Read-only access to known global operational settings.")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "unauthorized",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminSettingsController {
    private final AdminSettingsUseCase adminSettingsUseCase;

    /** Creates the controller with its settings use case.
     *
     * @param adminSettingsUseCase read-only settings operations
     */
    public AdminSettingsController(AdminSettingsUseCase adminSettingsUseCase) {
        this.adminSettingsUseCase = adminSettingsUseCase;
    }

    /** Returns the known settings and their persisted numeric values.
     *
     * @param actor authenticated administrator
     * @return complete settings list
     */
    @GetMapping
    @Operation(operationId = "listAdminSettings", summary = "List known global system settings",
            description = "Administrators only. Values are read from system_configuration; this endpoint does not update settings.")
    @ApiResponse(responseCode = "200", description = "Known system settings", useReturnTypeSchema = true)
    public ResponseEntity<List<AdminSettingResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<AdminSetting> settings = adminSettingsUseCase.list(actor);
        List<AdminSettingResponse> responses = new ArrayList<>();
        for (AdminSetting setting : settings) {
            responses.add(AdminSettingResponse.from(setting));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(responses));
    }
}