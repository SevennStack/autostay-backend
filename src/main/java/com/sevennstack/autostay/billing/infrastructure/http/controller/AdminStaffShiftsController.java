package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.StaffShiftUseCase;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftSummary;
import com.sevennstack.autostay.billing.infrastructure.http.dto.AdminStaffShiftResponse;
import com.sevennstack.autostay.billing.infrastructure.http.dto.StaffShiftTimesRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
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
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the staff-shift catalog to the administrator so shift schedules can be adjusted. */
@RestController
@RequestMapping("/api/admin/staff-shifts")
@Tag(name = "Staff shift administration", description = "Administrator access to the three staff shifts and their schedules.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminStaffShiftsController {
    private final StaffShiftUseCase staffShiftUseCase;

    /** Creates the controller with the staff-shift use case.
     *
     * @param staffShiftUseCase staff-shift administration operations
     */
    public AdminStaffShiftsController(StaffShiftUseCase staffShiftUseCase) {
        this.staffShiftUseCase = staffShiftUseCase;
    }

    /** Lists the configured shifts with their active assigned staff.
     *
     * @param actor authenticated administrator
     * @return configured shifts ordered by start time
     */
    @GetMapping
    @Operation(operationId = "listAdminStaffShifts", summary = "List staff shifts with assigned staff",
            description = "Small fixed catalog (morning, afternoon and night); accepts no filters or pagination. assignedStaff counts active users.")
    @ApiResponse(responseCode = "200", description = "Configured staff shifts", useReturnTypeSchema = true)
    public ResponseEntity<List<AdminStaffShiftResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(toResponse(staffShiftUseCase.list(actor)));
    }

    /** Replaces one shift's schedule.
     *
     * @param actor authenticated administrator
     * @param id shift identifier
     * @param request new schedule
     * @return all shifts after the change
     */
    @PutMapping("/{id}")
    @Operation(operationId = "updateStaffShiftTimes", summary = "Change a staff shift's schedule",
            description = "Times are whole minutes. endTime earlier than startTime means the shift crosses midnight; equal times are rejected. The new schedule cannot overlap another shift. Registers already opened keep their shift but show the new schedule. Audited.")
    @ApiResponse(responseCode = "200", description = "All shifts after the change", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "staff_shift_not_found", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "staff_shift_overlap", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<List<AdminStaffShiftResponse>> updateTimes(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable @Positive int id,
            @Valid @RequestBody StaffShiftTimesRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                toResponse(staffShiftUseCase.updateTimes(actor, id, request.startTime(), request.endTime())));
    }

    private static List<AdminStaffShiftResponse> toResponse(List<StaffShiftSummary> shifts) {
        return shifts.stream().map(AdminStaffShiftResponse::from).toList();
    }
}
