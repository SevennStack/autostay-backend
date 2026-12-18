package com.sevennstack.autostay.shared.infrastructure;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.in;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PUT /api/admin/settings through the real security chain and a real PostgreSQL: validation,
 * authorization, all-or-nothing, audit trail, and that the saved values reach the code that uses them.
 * The settings are shared by every test class, so each test puts the seeded values back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local") // enables /v3/api-docs, like the other settings tests
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminSettingsUpdateIntegrationTests {
    /** Values seeded by V13, V16 and V18. */
    private static final Map<String, String> SEEDED = Map.of(
            "pricing_grace_period_minutes", "10",
            "pricing_overtime_interval_minutes", "15",
            "reservation_deposit_percentage", "30",
            "reservation_no_show_grace_period_minutes", "20",
            "monthly_visit_discount_min_visits", "5",
            "monthly_visit_discount_percentage", "10",
            "shift_alert_minutes", "15");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired SystemConfigurationReader configurationReader;

    private String adminToken;

    @BeforeAll
    void loginAdministrator() throws Exception {
        adminToken = login("admin", "admin1234");
    }

    @AfterEach
    void restoreSeededValues() {
        SEEDED.forEach((key, value) -> jdbc.update(
                "UPDATE system_configuration SET configuration_value = ? WHERE configuration_key = ?", value, key));
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions putAs(String token, String body) throws Exception {
        var request = put("/api/admin/settings").contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            request.content(body);
        }
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private ResultActions putAsAdmin(String body) throws Exception {
        return putAs(adminToken, body);
    }

    private String storedValue(String key) {
        return jdbc.queryForObject("SELECT configuration_value FROM system_configuration WHERE configuration_key = ?",
                String.class, key);
    }

    private void assertNothingChanged() {
        SEEDED.forEach((key, value) -> assertThat(storedValue(key)).as(key).isEqualTo(value));
    }

    // ---- saving ------------------------------------------------------------------------------

    @Test
    void savesTheChangeAndTheCompleteListAndALaterReadShowTheNewValue() throws Exception {
        String response = putAsAdmin("{\"shift_alert_minutes\":20}")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JsonPath.<List<String>>read(response, "$[*].key")).hasSize(7);
        assertThat(JsonPath.<List<Number>>read(response, "$[?(@.key=='shift_alert_minutes')].value"))
                .singleElement().satisfies(value -> assertThat(value.intValue()).isEqualTo(20));
        // The other settings and every description are exactly as before.
        assertThat(JsonPath.<List<Number>>read(response, "$[?(@.key=='pricing_grace_period_minutes')].value"))
                .singleElement().satisfies(value -> assertThat(value.intValue()).isEqualTo(10));
        assertThat(JsonPath.<List<String>>read(response, "$[?(@.key=='shift_alert_minutes')].description"))
                .containsExactly("Minutos antes del fin del turno en que la habitación se marca en el tablero.");

        assertThat(storedValue("shift_alert_minutes")).isEqualTo("20");
        mvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key=='shift_alert_minutes')].value").value(20));
    }

    @Test
    void savesSeveralSettingsInOneRequestAndAcceptsEveryBoundary() throws Exception {
        putAsAdmin("""
                {"pricing_grace_period_minutes":60,"pricing_overtime_interval_minutes":1,
                 "reservation_deposit_percentage":0,"reservation_no_show_grace_period_minutes":240,
                 "monthly_visit_discount_min_visits":100,"monthly_visit_discount_percentage":100,
                 "shift_alert_minutes":120}""")
                .andExpect(status().isOk());

        assertThat(storedValue("pricing_grace_period_minutes")).isEqualTo("60");
        assertThat(storedValue("pricing_overtime_interval_minutes")).isEqualTo("1");
        assertThat(storedValue("reservation_deposit_percentage")).isEqualTo("0");
        assertThat(storedValue("reservation_no_show_grace_period_minutes")).isEqualTo("240");
        assertThat(storedValue("monthly_visit_discount_min_visits")).isEqualTo("100");
        assertThat(storedValue("monthly_visit_discount_percentage")).isEqualTo("100");
        assertThat(storedValue("shift_alert_minutes")).isEqualTo("120");
        // The widest values still work for the board view that casts the alert minutes to INT.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM v_room_board", Integer.class)).isNotNegative();
    }

    // ---- validation --------------------------------------------------------------------------

    @Test
    void invalidBodiesAnswer400WithTheirCodeAndChangeNothing() throws Exception {
        // Each case is [request body, expected error code].
        List<String[]> cases = List.of(
                new String[] {"{\"nope\":1}", "unknown_setting"},
                new String[] {"{\"shift_alert_minutes\":20,\"nope\":1}", "unknown_setting"},
                new String[] {"{\"pricing_grace_period_minutes\":0}", "invalid_setting_value"},
                new String[] {"{\"pricing_grace_period_minutes\":61}", "invalid_setting_value"},
                new String[] {"{\"pricing_overtime_interval_minutes\":0}", "invalid_setting_value"},
                new String[] {"{\"reservation_deposit_percentage\":101}", "invalid_setting_value"},
                new String[] {"{\"reservation_deposit_percentage\":-1}", "invalid_setting_value"},
                new String[] {"{\"monthly_visit_discount_min_visits\":0}", "invalid_setting_value"},
                new String[] {"{\"reservation_no_show_grace_period_minutes\":241}", "invalid_setting_value"},
                new String[] {"{\"shift_alert_minutes\":121}", "invalid_setting_value"},
                new String[] {"{\"shift_alert_minutes\":10.5}", "invalid_setting_value"},
                new String[] {"{\"shift_alert_minutes\":null}", "invalid_setting_value"},
                new String[] {"{\"shift_alert_minutes\":99999999999999999999}", "invalid_setting_value"},
                new String[] {"{\"shift_alert_minutes\":20,\"reservation_deposit_percentage\":101}", "invalid_setting_value"},
                new String[] {"{}", "invalid_request"},
                new String[] {"{\"shift_alert_minutes\":\"abc\"}", "invalid_request"},
                new String[] {"{\"shift_alert_minutes\":true}", "invalid_request"},
                new String[] {"{\"shift_alert_minutes\":[20]}", "invalid_request"},
                new String[] {"{\"shift_alert_minutes\":{\"a\":1}}", "invalid_request"},
                new String[] {"{\"shift_alert_minutes\":", "invalid_request"},
                new String[] {"[]", "invalid_request"},
                new String[] {"[{\"shift_alert_minutes\":20}]", "invalid_request"},
                new String[] {"\"text\"", "invalid_request"},
                new String[] {"null", "invalid_request"});
        for (String[] testCase : cases) {
            putAsAdmin(testCase[0]).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(testCase[1]));
            assertNothingChanged();
        }
        // No body at all.
        putAsAdmin(null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_request"));
        // An absurd exponent is refused either by the parser or by the range check, never as a server error.
        putAsAdmin("{\"shift_alert_minutes\":1e999999999}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(in(List.of("invalid_request", "invalid_setting_value"))));
        assertNothingChanged();
    }

    @Test
    void oneInvalidValueSavesNothingEvenWhenTheOthersAreValid() throws Exception {
        putAsAdmin("{\"shift_alert_minutes\":20,\"pricing_grace_period_minutes\":0,\"reservation_deposit_percentage\":40}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_setting_value"));

        assertNothingChanged();
    }

    // ---- authorization -----------------------------------------------------------------------

    @Test
    void everyRoleExceptAdministratorIsForbiddenAndAnonymousIsUnauthorizedWithoutChangingAnything() throws Exception {
        putAs(null, "{\"shift_alert_minutes\":20}").andExpect(status().isUnauthorized());
        // Demo accounts from V23: manager, receptionist, housekeeper and kitchen.
        for (String username : List.of("gerente", "recep1m", "camarera1a", "cocina1")) {
            putAs(login(username, "AutoStay2026"), "{\"shift_alert_minutes\":20}")
                    .andExpect(status().isForbidden());
        }
        assertNothingChanged();
    }

    // ---- the saved values reach the code that uses them --------------------------------------

    @Test
    void theSavedValuesAreUsedByTheReadersTheBoardViewAndThePriceQuote() throws Exception {
        putAsAdmin("{\"shift_alert_minutes\":40,\"pricing_grace_period_minutes\":12,\"reservation_deposit_percentage\":45}")
                .andExpect(status().isOk());

        assertThat(configurationReader.requirePositiveInteger("shift_alert_minutes")).isEqualTo(40);
        assertThat(configurationReader.requirePositiveInteger("pricing_grace_period_minutes")).isEqualTo(12);
        assertThat(configurationReader.requirePercentage("reservation_deposit_percentage")).isEqualByComparingTo("45");
        assertThat(jdbc.queryForObject("SELECT fn_numeric_configuration('shift_alert_minutes')", Integer.class))
                .isEqualTo(40);
    }

    @Test
    void aChangedGracePeriodChangesTheOvertimeChargeOfARealQuote() throws Exception {
        Map<String, Object> rate = jdbc.queryForMap("""
                SELECT r.room_type_id, r.stay_shift_id
                FROM rate r
                JOIN stay_shift s ON s.id = r.stay_shift_id AND s.code = '3H'
                JOIN overtime_rate o ON o.room_type_id = r.room_type_id
                WHERE r.valid_from <= CURRENT_DATE AND (r.valid_until IS NULL OR r.valid_until >= CURRENT_DATE)
                  AND o.valid_from <= CURRENT_DATE AND (o.valid_until IS NULL OR o.valid_until >= CURRENT_DATE)
                ORDER BY r.room_type_id LIMIT 1
                """);
        // Tomorrow, so the rates in force today apply whatever the clock and time zone say.
        String day = LocalDate.now().plusDays(1).toString();
        String quote = """
                {"roomTypeId":%s,"stayShiftId":%s,"checkIn":"%sT09:00:00","checkOut":"%sT12:40:00"}
                """.formatted(rate.get("room_type_id"), rate.get("stay_shift_id"), day, day);

        // 3h40 in a 3h shift is 40 minutes over: with the seeded 10-minute tolerance it is charged...
        mvc.perform(post("/api/pricing/quote").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(quote))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeIntervals").value(3));

        // ...and with a 60-minute tolerance, saved through the new endpoint, it is not.
        putAsAdmin("{\"pricing_grace_period_minutes\":60}").andExpect(status().isOk());
        mvc.perform(post("/api/pricing/quote").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(quote))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeIntervals").value(0))
                .andExpect(jsonPath("$.overtimeCharge").value(0));
    }

    // ---- audit trail -------------------------------------------------------------------------

    @Test
    void everyChangedSettingIsAuditedWithTheAdministratorAndItsOldAndNewValue() throws Exception {
        long lastAuditId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM audit_log", Long.class);
        int adminId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = 'admin'", Integer.class);

        // pricing_overtime_interval_minutes is sent with its current value, so it is not a change.
        putAsAdmin("{\"shift_alert_minutes\":20,\"reservation_deposit_percentage\":45,\"pricing_overtime_interval_minutes\":15}")
                .andExpect(status().isOk());

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT operation, user_id, new_values->>'configuration_key' AS setting,
                       old_values->>'configuration_value' AS old_value, new_values->>'configuration_value' AS new_value
                FROM audit_log
                WHERE id > ? AND table_name = 'system_configuration'
                ORDER BY setting
                """, lastAuditId);
        assertThat(rows).hasSize(2);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("operation")).isEqualTo("UPDATE");
            assertThat(row.get("user_id")).isEqualTo(adminId);
        });
        assertThat(rows.get(0)).containsEntry("setting", "reservation_deposit_percentage")
                .containsEntry("old_value", "30").containsEntry("new_value", "45");
        assertThat(rows.get(1)).containsEntry("setting", "shift_alert_minutes")
                .containsEntry("old_value", "15").containsEntry("new_value", "20");
    }

    @Test
    void aRejectedRequestLeavesNoAuditRows() throws Exception {
        long lastAuditId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM audit_log", Long.class);

        putAsAdmin("{\"shift_alert_minutes\":20,\"pricing_grace_period_minutes\":0}").andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE id > ? AND table_name = 'system_configuration'",
                Integer.class, lastAuditId)).isZero();
    }

    // ---- documentation -----------------------------------------------------------------------

    @Test
    void theOpenApiDocumentDescribesTheUpdate() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].put.operationId").value("updateAdminSettings"))
                .andExpect(jsonPath("$.paths['/api/admin/settings'].put.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].put.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].put.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].get.operationId").value("listAdminSettings"));
    }
}
