package com.sevennstack.autostay.shared.infrastructure.http.controller;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import com.sevennstack.autostay.shared.application.usecase.AdminSettingsUseCase;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.AdminSettingResponse;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.shared.infrastructure.http.dto.SettingActiveRequest;
import com.sevennstack.autostay.shared.infrastructure.http.dto.SettingCreateRequest;
import com.sevennstack.autostay.shared.infrastructure.http.dto.SettingDetailsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the global system rules for administrators to read, create, edit and deactivate. */
@RestController
@RequestMapping("/api/admin/settings")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "System settings", description = "Administrator access to known global operational settings.")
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
     * @param adminSettingsUseCase settings operations
     */
    public AdminSettingsController(AdminSettingsUseCase adminSettingsUseCase) {
        this.adminSettingsUseCase = adminSettingsUseCase;
    }

    /** Returns the rules, active and inactive, with their values and the data needed to draw and validate them.
     *
     * @param actor authenticated administrator
     * @return complete rule list in screen order
     */
    @GetMapping
    @Operation(operationId = "listAdminSettings", summary = "List the global system rules",
            description = "Administrators only. Returns every rule, active or not, in screen order, with its value, "
                    + "name, group, unit, range, and Spanish description (null when it has none). "
                    + "system=true marks the rules the system reads: they cannot be deactivated or re-ranged.")
    @ApiResponse(responseCode = "200", description = "Global system rules", useReturnTypeSchema = true)
    public ResponseEntity<List<AdminSettingResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        return ok(adminSettingsUseCase.list(actor));
    }

    /** Saves the values that changed and returns the complete updated list.
     *
     * @param actor authenticated administrator
     * @param changes new integer values by rule key; only the keys that change
     * @return complete rule list after the update
     */
    @PutMapping
    @Operation(operationId = "updateAdminSettings", summary = "Update the values of global system rules",
            description = "Administrators only. Send only the keys that change, as numbers: {\"shift_alert_minutes\": 20}. "
                    + "Each value must be an integer inside the rule's own min and max, and the rule must be active. "
                    + "All values are validated before any is saved, so one invalid value changes nothing. "
                    + "Each change is recorded in the audit log.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Complete rule list after the update",
                    useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400",
                    description = "invalid_request (malformed or empty body), unknown_setting (no such active rule), "
                            + "or invalid_setting_value (null, not an integer, or outside the rule's range)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<List<AdminSettingResponse>> update(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestBody Map<String, BigDecimal> changes) {
        return ok(adminSettingsUseCase.update(actor, changes));
    }

    /** Creates a rule.
     *
     * @param actor authenticated administrator
     * @param request fields of the new rule
     * @return the created rule
     */
    @PostMapping
    @Operation(operationId = "createAdminSetting", summary = "Create a global system rule",
            description = "Administrators only. The rule is stored, listed and editable, but nothing in the system "
                    + "reads it until code is written for it. min and max are integers from 0 to 1000000, "
                    + "and value must be inside them. The key cannot change afterwards.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rule created", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400",
                    description = "invalid_request, invalid_setting_range (min/max not integers, out of bounds or "
                            + "min > max) or invalid_setting_value (value outside min and max)",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "setting_already_exists",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<AdminSettingResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody SettingCreateRequest request) {
        AdminSettingResponse response = AdminSettingResponse.from(adminSettingsUseCase.create(actor, request.key(),
                request.name(), request.description(), request.group(), request.unit(), request.min(),
                request.max(), request.value()));
        return ResponseEntity.created(URI.create("/api/admin/settings/" + response.key()))
                .cacheControl(CacheControl.noStore()).body(response);
    }

    /** Replaces the name, description, group, unit and range of a rule.
     *
     * @param actor authenticated administrator
     * @param key rule identifier
     * @param request replacement fields
     * @return the updated rule
     */
    @PutMapping("/{key}")
    @Operation(operationId = "updateAdminSettingDetails", summary = "Update the details of a global system rule",
            description = "Administrators only. Replaces name, description, group, unit, min and max; the value "
                    + "changes through the settings update. For the rules the system reads (system=true) only "
                    + "name and description may change: sending a different group, unit, min or max answers "
                    + "setting_protected. The current value must stay inside the new range.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rule updated", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400",
                    description = "invalid_request, invalid_setting_range or invalid_setting_value",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "setting_not_found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "setting_protected",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<AdminSettingResponse> updateDetails(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String key, @Valid @RequestBody SettingDetailsRequest request) {
        AdminSettingResponse response = AdminSettingResponse.from(adminSettingsUseCase.updateDetails(actor, key,
                request.name(), request.description(), request.group(), request.unit(), request.min(),
                request.max()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Deactivates or reactivates a rule.
     *
     * @param actor authenticated administrator
     * @param key rule identifier
     * @param request desired active state
     * @return the updated rule
     */
    @PatchMapping("/{key}/active")
    @Operation(operationId = "setAdminSettingActive", summary = "Activate or deactivate a global system rule",
            description = "Administrators only. Rules are never deleted: a deactivated rule stays stored, in the audit "
                    + "log, and can be reactivated. The rules the system reads (system=true) cannot be deactivated.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rule state updated", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "404", description = "setting_not_found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "setting_protected",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<AdminSettingResponse> setActive(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable String key, @Valid @RequestBody SettingActiveRequest request) {
        AdminSettingResponse response = AdminSettingResponse.from(
                adminSettingsUseCase.setActive(actor, key, request.active()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Builds the uncached 200 response shared by the read and update endpoints. */
    private static ResponseEntity<List<AdminSettingResponse>> ok(List<AdminSetting> settings) {
        List<AdminSettingResponse> responses = new ArrayList<>();
        for (AdminSetting setting : settings) {
            responses.add(AdminSettingResponse.from(setting));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(responses));
    }
}