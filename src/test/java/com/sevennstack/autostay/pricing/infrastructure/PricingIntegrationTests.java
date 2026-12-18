package com.sevennstack.autostay.pricing.infrastructure;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.OvertimeRateUpdateRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RateUpdateRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.SurchargeDayUpdateRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies pricing HTTP endpoints and database-backed configuration. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PricingIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private int roomTypeId;
    private int shiftId;

    /** Recreates the pricing rows needed by each integration scenario. */
    @BeforeEach
    void setUp() {
        // Resolve the room type and clear rates left by earlier test scenarios.
        roomTypeId = jdbc.queryForObject("SELECT id FROM room_type WHERE name = 'Estándar'", Integer.class);
        jdbc.update("DELETE FROM rate");
        jdbc.update("DELETE FROM overtime_rate");
        shiftId = jdbc.queryForObject("""
                INSERT INTO stay_shift (code, name, duration_minutes)
                VALUES ('3H', '3 horas', 180)
                ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name,
                    duration_minutes = EXCLUDED.duration_minutes, start_time = NULL, end_time = NULL
                RETURNING id
                """, Integer.class);
        // Seed the base and overtime rates used by quote tests.
        jdbc.update("""
                INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from)
                VALUES (?, ?, ?, ?)
                """, roomTypeId, shiftId, new BigDecimal("120.00"), LocalDate.of(2026, 1, 1));
        jdbc.update("""
                INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from)
                VALUES (?, ?, ?)
                """, roomTypeId, new BigDecimal("40.00"), LocalDate.of(2026, 1, 1));
        // Configure the weekdays needed by surcharge scenarios.
        jdbc.update("""
                INSERT INTO surcharge_day (iso_day, name, percentage)
                VALUES (4, 'Jueves', 0), (5, 'Viernes', 20)
                ON CONFLICT (iso_day) DO UPDATE SET name = EXCLUDED.name, percentage = EXCLUDED.percentage
                """);
    }

    /** Calculates the acceptance scenario using values loaded from PostgreSQL. */
    @Test
    void calculatesTheAcceptanceScenarioFromConfiguredDatabaseValues() throws Exception {
        // Request a quote through the authenticated HTTP endpoint.
        mvc.perform(post("/api/pricing/quote")
                        .with(actor(Role.RECEPTIONIST))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomTypeId":%d,"stayShiftId":%d,
                                 "checkIn":"2026-12-10T09:00:00","checkOut":"2026-12-10T12:40:00"}
                                """.formatted(roomTypeId, shiftId)))
                // Verify the response contains the expected base, overtime, and total amounts.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedShiftPrice").value(120.00))
                .andExpect(jsonPath("$.overtimeIntervals").value(3))
                .andExpect(jsonPath("$.overtimeCharge").value(30.00))
                .andExpect(jsonPath("$.totalPrice").value(150.00));
    }

    /** Applies the configured Friday surcharge to the base and overtime rates. */
    @Test
    void appliesTheConfiguredFridaySurchargeToBaseAndOvertime() throws Exception {
        // Request a Friday quote with overtime.
        mvc.perform(post("/api/pricing/quote")
                        .with(actor(Role.RECEPTIONIST))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomTypeId":%d,"stayShiftId":%d,
                                 "checkIn":"2026-12-11T09:00:00","checkOut":"2026-12-11T12:40:00"}
                                """.formatted(roomTypeId, shiftId)))
                // Verify the surcharge-adjusted rates and final amount.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedShiftPrice").value(144.00))
                .andExpect(jsonPath("$.appliedOvertimeHourlyRate").value(48.00))
                .andExpect(jsonPath("$.overtimeCharge").value(36.00))
                .andExpect(jsonPath("$.totalPrice").value(180.00));
    }

    /** Resolves the configured overnight shift across midnight. */
    @Test
    void calculatesNightShiftAcrossMidnightUsingItsConfiguredTimes() throws Exception {
        // Add a rate for the overnight shift configured by the migration.
        int nightShiftId = jdbc.queryForObject("SELECT id FROM stay_shift WHERE code = 'NIGHT'", Integer.class);
        jdbc.update("""
                INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from)
                VALUES (?, ?, ?, ?)
                """, roomTypeId, nightShiftId, new BigDecimal("175.00"), LocalDate.of(2026, 1, 1));

        // Quote the shift from its configured start through its end time.
        mvc.perform(post("/api/pricing/quote")
                        .with(actor(Role.RECEPTIONIST))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomTypeId":%d,"stayShiftId":%d,
                                 "checkIn":"2026-12-10T22:00:00","checkOut":"2026-12-11T06:00:00"}
                                """.formatted(roomTypeId, nightShiftId)))
                // Confirm the overnight duration does not produce overtime.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedShiftPrice").value(175.00))
                .andExpect(jsonPath("$.overtimeIntervals").value(0))
                .andExpect(jsonPath("$.totalPrice").value(175.00));
    }

    /** Denies price quotes to roles without pricing access. */
    @Test
    void deniesPricingQuotesToUnauthorizedRoles() throws Exception {
        // Attempt a quote as a housekeeping user.
        mvc.perform(post("/api/pricing/quote")
                        .with(actor(Role.HOUSEKEEPER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomTypeId":%d,"stayShiftId":%d,
                                 "checkIn":"2026-12-10T09:00:00","checkOut":"2026-12-10T12:40:00"}
                                """.formatted(roomTypeId, shiftId)))
                // Verify authorization rejects the request.
                .andExpect(status().isForbidden());
    }

    /** Updates rates while preserving the previous version for historical dates. */
    @Test
    void adminCanReadAndUpdateRatesWithoutChangingPastValues() throws Exception {
        // Build a complete update for each room type, shift, and weekday.
        List<Integer> roomTypeIds = jdbc.queryForList("SELECT id FROM room_type ORDER BY id", Integer.class);
        List<Integer> shiftIds = jdbc.queryForList("SELECT id FROM stay_shift ORDER BY id", Integer.class);
        List<RateUpdateRequest> rates = new ArrayList<>();
        for (int currentRoomTypeId : roomTypeIds) {
            for (int currentShiftId : shiftIds) {
                BigDecimal amount = currentRoomTypeId == roomTypeId && currentShiftId == shiftId
                        ? new BigDecimal("125.00") : new BigDecimal("200.00");
                rates.add(new RateUpdateRequest(currentRoomTypeId, currentShiftId, amount));
            }
        }

        List<OvertimeRateUpdateRequest> overtime = new ArrayList<>();
        for (int currentRoomTypeId : roomTypeIds) {
            overtime.add(new OvertimeRateUpdateRequest(currentRoomTypeId, new BigDecimal("50.00")));
        }

        List<SurchargeDayUpdateRequest> surchargeDays = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            BigDecimal percentage = day >= 5 ? new BigDecimal("20.00") : BigDecimal.ZERO;
            surchargeDays.add(new SurchargeDayUpdateRequest(day, percentage));
        }

        // Confirm an administrator can read the complete current configuration.
        mvc.perform(get("/api/admin/rates").with(actor(Role.ADMINISTRATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomTypes.length()").value(3))
                .andExpect(jsonPath("$.stayShifts.length()").value(4))
                .andExpect(jsonPath("$.surchargeDays.length()").value(7));

        // Save the new values and verify the response includes the updated catalogs.
        mvc.perform(put("/api/admin/rates")
                        .with(actor(Role.ADMINISTRATOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateRequestJson(rates, overtime, surchargeDays)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rates.length()").value(12))
                .andExpect(jsonPath("$.overtime.length()").value(3));

        // Confirm the prior rate was closed and the new rate starts today.
        LocalDate today = LocalDate.now(java.time.Clock.systemUTC());
        assertThat(jdbc.queryForObject("""
                SELECT valid_until FROM rate WHERE room_type_id = ? AND stay_shift_id = ? AND valid_from = ?
                """, LocalDate.class, roomTypeId, shiftId, LocalDate.of(2026, 1, 1)))
                .isEqualTo(today.minusDays(1));
        assertThat(jdbc.queryForObject("""
                SELECT amount FROM rate WHERE room_type_id = ? AND stay_shift_id = ? AND valid_from = ?
                """, BigDecimal.class, roomTypeId, shiftId, today))
                .isEqualByComparingTo("125.00");
    }

    /** Builds an authenticated request principal for the supplied role.
     *
     * @param role role granted to the test principal
     * @return request processor that authenticates the principal
     */
    private RequestPostProcessor actor(Role role) {
        var principal = new AuthenticatedUser(1, "pricing-test", role, 1);
        var authority = new SimpleGrantedAuthority("ROLE_" + role.name());
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of(authority)));
    }

    /** Serializes administrative update lists into the endpoint request body.
     *
     * @param rates base-rate changes
     * @param overtime overtime-rate changes
     * @param surchargeDays weekday surcharge changes
     * @return JSON request body
     */
    private String updateRequestJson(List<RateUpdateRequest> rates, List<OvertimeRateUpdateRequest> overtime,
            List<SurchargeDayUpdateRequest> surchargeDays) {
        // Serialize each update category separately to keep the request structure clear.
        StringJoiner rateValues = new StringJoiner(",");
        for (RateUpdateRequest rate : rates) {
            String rateJson = "{\"roomTypeId\":%d,\"stayShiftId\":%d,\"amount\":%s}"
                    .formatted(rate.roomTypeId(), rate.stayShiftId(), rate.amount());
            rateValues.add(rateJson);
        }

        StringJoiner overtimeValues = new StringJoiner(",");
        for (OvertimeRateUpdateRequest rate : overtime) {
            String overtimeJson = "{\"roomTypeId\":%d,\"hourlyAmount\":%s}"
                    .formatted(rate.roomTypeId(), rate.hourlyAmount());
            overtimeValues.add(overtimeJson);
        }

        StringJoiner surchargeValues = new StringJoiner(",");
        for (SurchargeDayUpdateRequest day : surchargeDays) {
            String surchargeJson = "{\"isoDay\":%d,\"percentage\":%s}"
                    .formatted(day.isoDay(), day.percentage());
            surchargeValues.add(surchargeJson);
        }

        return "{\"rates\":[%s],\"overtime\":[%s],\"surchargeDays\":[%s]}"
                .formatted(rateValues, overtimeValues, surchargeValues);
    }
}