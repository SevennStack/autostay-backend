package com.sevennstack.autostay.housekeeping.infrastructure.http.controller;

import com.sevennstack.autostay.housekeeping.application.usecase.HousekeepingUseCase;
import com.sevennstack.autostay.housekeeping.domain.enums.HousekeepingDirection;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.CleaningAssigneeRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.CleaningTaskListRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.CleaningTaskResponse;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.CompleteCleaningRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.FaultReportListRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.FaultReportResponse;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.FaultStatusRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.HousekeeperResponse;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.HousekeepingRoomResponse;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.HousekeepingSelectorRequest;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.ReportFaultRequest;
import com.sevennstack.autostay.identity.application.usecase.HousekeepingStaffUseCase;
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
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Housekeeping", description = "Branch-scoped cleaning tasks and fault reports. Housekeepers own their actions; management supervises its branch. All collections return paginated content, never an unbounded array.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: role, branch or assignee mismatch", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "cleaning_task_not_found, fault_report_not_found, room_not_found or housekeeper_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "Invalid lifecycle state, duplicate open fault or room not ready", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class HousekeepingController {
    private final HousekeepingUseCase housekeepingUseCase;
    private final HousekeepingStaffUseCase housekeepingStaffUseCase;

    public HousekeepingController(HousekeepingUseCase housekeepingUseCase, HousekeepingStaffUseCase housekeepingStaffUseCase) {
        this.housekeepingUseCase = housekeepingUseCase;
        this.housekeepingStaffUseCase = housekeepingStaffUseCase;
    }

    @GetMapping("/api/cleaning-tasks/mine")
    @Operation(summary = "List the authenticated housekeeper's tasks", description = "Open tasks plus tasks completed today in the configured business time zone. Supports comma-separated status, q, page, size, sort and direction. Defaults: page=0, size=20 (max 100), createdAt DESC. Only the current assignee can read her tasks; housekeeperId cannot select another person.")
    @ApiResponse(responseCode = "200", description = "Page of own cleaning tasks", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<CleaningTaskResponse>> mine(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject CleaningTaskListRequest request) {
        return ok(PageResponse.from(housekeepingUseCase.tasks(actor, request.toQuery(), true).map(CleaningTaskResponse::from)));
    }

    @GetMapping("/api/cleaning-tasks")
    @Operation(summary = "List branch cleaning tasks for management", description = "Same collection defaults as /mine; housekeeperId optionally filters one assignee. Completed tasks are limited to the current business day. Scope always comes from the manager's assigned branch.")
    @ApiResponse(responseCode = "200", description = "Page of branch cleaning tasks", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<CleaningTaskResponse>> tasks(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject CleaningTaskListRequest request) {
        return ok(PageResponse.from(housekeepingUseCase.tasks(actor, request.toQuery(), false).map(CleaningTaskResponse::from)));
    }

    @PatchMapping("/api/cleaning-tasks/{id}/assignee")
    @Operation(summary = "Assign or reassign an open cleaning task", description = "Branch manager only; target must be an active housekeeper in the same branch. Reassignment of an in-progress task preserves startedAt.")
    @ApiResponse(responseCode = "200", description = "Assigned task", useReturnTypeSchema = true)
    public ResponseEntity<CleaningTaskResponse> assign(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int id, @Valid @RequestBody CleaningAssigneeRequest request) {
        return ok(CleaningTaskResponse.from(housekeepingUseCase.assign(actor, id, request.housekeeperId())));
    }

    @PostMapping("/api/cleaning-tasks/{id}/start")
    @Operation(summary = "Start an assigned cleaning task", description = "Assigned housekeeper only. Saves startedAt on the server. Repeated starts return 409 cleaning_task_not_assigned.")
    @ApiResponse(responseCode = "200", description = "Started task", useReturnTypeSchema = true)
    public ResponseEntity<CleaningTaskResponse> start(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int id) {
        return ok(CleaningTaskResponse.from(housekeepingUseCase.start(actor, id)));
    }

    @PostMapping("/api/cleaning-tasks/{id}/complete")
    @Operation(summary = "Confirm cleaning completion and reconcile room readiness", description = "Assigned housekeeper only. Notes are optional, at most 300 characters. Returns AVAILABLE only when no unresolved fault exists; otherwise MAINTENANCE. Duration is server-calculated in minutes, with two decimal places.")
    @ApiResponse(responseCode = "200", description = "Completed task with actual roomStatus", useReturnTypeSchema = true)
    public ResponseEntity<CleaningTaskResponse> complete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int id, @Valid @RequestBody(required = false) CompleteCleaningRequest request) {
        return ok(CleaningTaskResponse.from(housekeepingUseCase.complete(actor, id, request == null ? null : request.notes())));
    }

    @GetMapping("/api/housekeeping/rooms")
    @Operation(summary = "List active branch rooms for fault reporting", description = "Housekeeper only; no guest or stay identifiers. Defaults: page=0, size=20 (max 100), number ASC. Supports q and allowlisted sort.")
    @ApiResponse(responseCode = "200", description = "Page of room selector items", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<HousekeepingRoomResponse>> rooms(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject HousekeepingSelectorRequest request) {
        return ok(PageResponse.from(housekeepingUseCase.rooms(actor, request.toQuery("number")).map(HousekeepingRoomResponse::from)));
    }

    @GetMapping("/api/housekeepers")
    @Operation(summary = "List active branch housekeepers and open task counts", description = "Manager only. Defaults: page=0, size=20 (max 100), fullName ASC. Supports literal name search q and sort=id/fullName/openTasks.")
    @ApiResponse(responseCode = "200", description = "Page of eligible staff", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<HousekeeperResponse>> housekeepers(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject HousekeepingSelectorRequest request) {
        var query = request.toQuery("fullName");
        return ok(PageResponse.from(housekeepingStaffUseCase.list(actor, query.q(), query.page(), query.size(), query.sort(),
                query.direction() == HousekeepingDirection.ASC).map(HousekeeperResponse::from)));
    }

    @PostMapping("/api/fault-reports")
    @Operation(summary = "Report a room fault", description = "Housekeeper only, in the assigned branch. AVAILABLE/CLEANING becomes MAINTENANCE immediately. OCCUPIED/RESERVED is retained, but readiness guards block sale and cleaning completion holds the room if repair is still outstanding. Only one unresolved report is permitted per room.")
    @ApiResponse(responseCode = "201", description = "Created fault with actual roomStatus", useReturnTypeSchema = true)
    public ResponseEntity<FaultReportResponse> report(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ReportFaultRequest request) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(FaultReportResponse.from(
                housekeepingUseCase.reportFault(actor, request.roomId(), request.priority(), request.description())));
    }

    @GetMapping("/api/fault-reports/mine")
    @Operation(summary = "List the authenticated housekeeper's fault reports", description = "Includes resolved history, always scoped by reporter and branch. Filters: roomId, status, priority, q. Defaults: page=0, size=20 (max 100), reportedAt DESC.")
    @ApiResponse(responseCode = "200", description = "Page of own fault reports", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<FaultReportResponse>> myFaults(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject FaultReportListRequest request) {
        return ok(PageResponse.from(housekeepingUseCase.faults(actor, request.toQuery(), true).map(FaultReportResponse::from)));
    }

    @GetMapping("/api/fault-reports")
    @Operation(summary = "List fault reports in the manager's branch", description = "Same filters and pagination as /mine; includes reportedByName. No branch override is accepted for supervision.")
    @ApiResponse(responseCode = "200", description = "Page of branch fault reports", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<FaultReportResponse>> faults(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject FaultReportListRequest request) {
        return ok(PageResponse.from(housekeepingUseCase.faults(actor, request.toQuery(), false).map(FaultReportResponse::from)));
    }

    @PatchMapping("/api/fault-reports/{id}/status")
    @Operation(summary = "Advance fault repair status", description = "Branch manager only: OPEN to IN_REPAIR or RESOLVED, IN_REPAIR to RESOLVED. Resolving never skips unfinished cleaning or evicts an occupied guest/reservation. No reopening or deletion of reports.")
    @ApiResponse(responseCode = "200", description = "Updated fault with actual roomStatus", useReturnTypeSchema = true)
    public ResponseEntity<FaultReportResponse> update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int id, @Valid @RequestBody FaultStatusRequest request) {
        return ok(FaultReportResponse.from(housekeepingUseCase.updateFault(actor, id, request.status(), request.resolutionNotes())));
    }

    private <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
}
