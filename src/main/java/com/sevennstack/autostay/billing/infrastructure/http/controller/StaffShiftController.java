package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.CashRegisterUseCase;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.infrastructure.http.dto.StaffShiftResponse;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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

/** Exposes the configured staff shifts used by cash-register screens. */
@RestController
@RequestMapping("/api/staff-shifts")
@Tag(name = "Staff shifts", description = "Configured staff work shifts for cash-register opening.")
@SecurityRequirement(name = "bearerAuth")
public class StaffShiftController {
    private final CashRegisterUseCase cashRegisterUseCase;

    /** Creates the controller with the cash-register use case.
     *
     * @param cashRegisterUseCase cash-register operations
     */
    public StaffShiftController(CashRegisterUseCase cashRegisterUseCase) {
        this.cashRegisterUseCase = cashRegisterUseCase;
    }

    /** Lists configured shifts for a receptionist or manager at a branch.
     *
     * @param actor authenticated user
     * @return configured shifts
     */
    @GetMapping
    @Operation(operationId = "listStaffShifts", summary = "List configured staff shifts")
    @ApiResponse(responseCode = "200", description = "Configured staff shifts", useReturnTypeSchema = true)
    public ResponseEntity<List<StaffShiftResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<StaffShiftDetails> shifts = cashRegisterUseCase.listStaffShifts(actor);
        List<StaffShiftResponse> response = new ArrayList<>();
        for (StaffShiftDetails shift : shifts) {
            response.add(StaffShiftResponse.from(shift));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(response));
    }
}