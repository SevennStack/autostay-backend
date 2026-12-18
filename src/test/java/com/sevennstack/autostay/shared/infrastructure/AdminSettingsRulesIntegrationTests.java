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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Create, edit and deactivate rules through the real security chain and a real PostgreSQL: validation,
 * the protection of the seven rules the system reads, authorization, the audit trail, and that none of it
 * disturbs the values the rest of the system reads. The rules are shared by every test class, so each
 * test removes what it created and puts the seven back as they were.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local") // enables /v3/api-docs, like the other settings tests
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminSettingsRulesIntegrationTests {
    private static final List<String> SYSTEM_KEYS = List.of(
            "pricing_grace_period_minutes", "pricing_overtime_interval_minutes", "reservation_deposit_percentage",
            "reservation_no_show_grace_period_minutes", "monthly_visit_discount_min_visits",
            "monthly_visit_discount_percentage", "shift_alert_minutes");
    private static final String KEY = "qa_rule_one";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired SystemConfigurationReader configurationReader;

    private String adminToken;
    private List<Map<String, Object>> systemRulesBefore;

    @BeforeAll
    void snapshotAndLogin() throws Exception {
        adminToken = login("admin", "admin1234");
        systemRulesBefore = jdbc.queryForList("""
                SELECT configuration_key, configuration_value, description, name, active FROM system_configuration
                WHERE configuration_key IN (?, ?, ?, ?, ?, ?, ?)
                """, SYSTEM_KEYS.toArray());
        assertThat(systemRulesBefore).hasSize(7);
    }

    @AfterEach
    void removeCreatedRulesAndRestoreTheSystemOnes() {
        jdbc.update("DELETE FROM system_configuration WHERE configuration_key LIKE 'qa_rule_%'");
        for (Map<String, Object> row : systemRulesBefore) {
            jdbc.update("""
                    UPDATE system_configuration SET configuration_value = ?, description = ?, name = ?, active = ?
                    WHERE configuration_key = ?
                    """, row.get("configuration_value"), row.get("description"), row.get("name"), row.get("active"),
                    row.get("configuration_key"));
        }
    }

    // ---- helpers -----------------------------------------------------------------------------

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions send(HttpMethod method, String path, String token, String body) throws Exception {
        var builder = request(method, path).contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            builder.content(body);
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(builder);
    }

    private ResultActions asAdmin(HttpMethod method, String path, String body) throws Exception {
        return send(method, path, adminToken, body);
    }

    private static String createBody(String key, String extra) {
        return """
                {"key":"%s","name":"Regla QA","description":"Descripción QA","group":"Extras QA","unit":"min",
                 "min":0,"max":100,"value":10%s}""".formatted(key, extra);
    }

    private static String detailsBody(String name, String description, String group, String unit, String min, String max) {
        return """
                {"name":%s,"description":%s,"group":%s,"unit":%s,"min":%s,"max":%s}"""
                .formatted(name, description, group, unit, min, max);
    }

    private static final String VALID_DETAILS = detailsBody("\"Nombre nuevo\"", "\"Texto nuevo\"", "\"Otro grupo\"",
            "\"horas\"", "5", "50");

    private ResultActions createRule() throws Exception {
        return asAdmin(HttpMethod.POST, "/api/admin/settings", createBody(KEY, ""));
    }

    private String list() throws Exception {
        return asAdmin(HttpMethod.GET, "/api/admin/settings", null).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private int namedRules() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM system_configuration WHERE name IS NOT NULL", Integer.class);
    }

    private Map<String, Object> row(String key) {
        return jdbc.queryForMap("SELECT * FROM system_configuration WHERE configuration_key = ?", key);
    }

    private boolean exists(String key) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM system_configuration WHERE configuration_key = ?",
                Integer.class, key) > 0;
    }

    private void assertSystemRulesUnchanged() {
        for (Map<String, Object> before : systemRulesBefore) {
            Map<String, Object> now = row((String) before.get("configuration_key"));
            assertThat(now.get("configuration_value")).as("%s value", before.get("configuration_key"))
                    .isEqualTo(before.get("configuration_value"));
            assertThat(now.get("name")).as("%s name", before.get("configuration_key")).isEqualTo(before.get("name"));
            assertThat(now.get("description")).isEqualTo(before.get("description"));
            assertThat(now.get("active")).isEqualTo(true);
        }
    }

    // ---- the whole life of a rule ------------------------------------------------------------

    @Test
    void aRuleCanBeCreatedListedEditedValuedDeactivatedAndReactivated() throws Exception {
        createRule().andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/admin/settings/" + KEY))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.key").value(KEY)).andExpect(jsonPath("$.name").value("Regla QA"))
                .andExpect(jsonPath("$.description").value("Descripción QA"))
                .andExpect(jsonPath("$.group").value("Extras QA")).andExpect(jsonPath("$.unit").value("min"))
                .andExpect(jsonPath("$.min").value(0)).andExpect(jsonPath("$.max").value(100))
                .andExpect(jsonPath("$.value").value(10)).andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.system").value(false)).andExpect(jsonPath("$.reference").doesNotExist());

        // It is listed after the seven, in screen order.
        List<String> keys = JsonPath.read(list(), "$[*].key");
        assertThat(keys).hasSize(8);
        assertThat(keys.getLast()).isEqualTo(KEY);
        assertThat(jdbc.queryForObject("SELECT sort_order FROM system_configuration WHERE configuration_key = ?",
                Integer.class, KEY)).isGreaterThan(70);

        // Its value is saved through the regular settings update, validated against its own range.
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"" + KEY + "\":20}").andExpect(status().isOk());
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"" + KEY + "\":101}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_setting_value"));
        assertThat(row(KEY).get("configuration_value")).isEqualTo("20");

        // Its details are replaced (new range 5 to 50), the value stays.
        asAdmin(HttpMethod.PUT, "/api/admin/settings/" + KEY, VALID_DETAILS).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nombre nuevo")).andExpect(jsonPath("$.description").value("Texto nuevo"))
                .andExpect(jsonPath("$.group").value("Otro grupo")).andExpect(jsonPath("$.unit").value("horas"))
                .andExpect(jsonPath("$.min").value(5)).andExpect(jsonPath("$.max").value(50))
                .andExpect(jsonPath("$.value").value(20));
        // The new range applies to later values.
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"" + KEY + "\":51}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_setting_value"));

        // Deactivated, it is still listed (so it can be reactivated) but no longer takes values.
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", "{\"active\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        assertThat(JsonPath.<List<Boolean>>read(list(), "$[?(@.key=='" + KEY + "')].active")).containsExactly(false);
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"" + KEY + "\":20}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_setting"));

        asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", "{\"active\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"" + KEY + "\":30}").andExpect(status().isOk());
        assertThat(row(KEY).get("configuration_value")).isEqualTo("30");
        assertSystemRulesUnchanged();
    }

    @Test
    void aTakenKeyAnswers409IncludingTheKeysTheSystemReads() throws Exception {
        createRule().andExpect(status().isCreated());

        createRule().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("setting_already_exists"));
        asAdmin(HttpMethod.POST, "/api/admin/settings", createBody("shift_alert_minutes", ""))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("setting_already_exists"));
        // A deactivated rule still owns its key.
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", "{\"active\":false}").andExpect(status().isOk());
        createRule().andExpect(status().isConflict());
        assertSystemRulesUnchanged();
    }

    // ---- validation --------------------------------------------------------------------------

    @Test
    void invalidNewRulesAnswer400WithTheirCodeAndStoreNothing() throws Exception {
        String ok = "\"name\":\"Regla QA\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10";
        List<String[]> cases = List.of(
                new String[] {"{" + ok + "}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"QA_RULE_X\"," + ok + "}", "invalid_request"},
                new String[] {"{\"key\":\"qa\"," + ok + "}", "invalid_request"},
                new String[] {"{\"key\":\"1qa_rule_x\"," + ok + "}", "invalid_request"},
                new String[] {"{\"key\":\"qa rule x\"," + ok + "}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"" + "n".repeat(101) + "\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"" + "u".repeat(21) + "\",\"min\":0,\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"description\":\"" + "d".repeat(256) + "\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"max\":100,\"value\":10}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":\"abc\"}", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":true,\"value\":10}", "invalid_request"},
                new String[] {"{}", "invalid_request"},
                new String[] {"[]", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",", "invalid_request"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":1.5,\"max\":100,\"value\":10}", "invalid_setting_range"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":-1,\"max\":100,\"value\":10}", "invalid_setting_range"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":1000001,\"value\":10}", "invalid_setting_range"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":50,\"max\":10,\"value\":20}", "invalid_setting_range"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":101}", "invalid_setting_value"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":10,\"max\":100,\"value\":9}", "invalid_setting_value"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":10.5}", "invalid_setting_value"},
                new String[] {"{\"key\":\"qa_rule_x\",\"name\":\"N\",\"group\":\"G\",\"unit\":\"min\",\"min\":0,\"max\":100,\"value\":99999999999999999999}", "invalid_setting_value"});
        for (String[] testCase : cases) {
            asAdmin(HttpMethod.POST, "/api/admin/settings", testCase[0]).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(testCase[1]));
            assertThat(exists("qa_rule_x")).as(testCase[0]).isFalse();
            assertThat(namedRules()).as(testCase[0]).isEqualTo(7);
        }
        asAdmin(HttpMethod.POST, "/api/admin/settings", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        assertSystemRulesUnchanged();
    }

    @Test
    void invalidDetailsAnswer400AnUnknownRuleAnswers404AndNothingChanges() throws Exception {
        createRule().andExpect(status().isCreated());
        Map<String, Object> before = row(KEY);
        List<String[]> cases = List.of(
                new String[] {detailsBody("\"\"", "null", "\"G\"", "\"min\"", "0", "100"), "invalid_request"},
                new String[] {detailsBody("\"N\"", "\"" + "d".repeat(256) + "\"", "\"G\"", "\"min\"", "0", "100"), "invalid_request"},
                new String[] {detailsBody("\"N\"", "null", "null", "\"min\"", "0", "100"), "invalid_request"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "null", "100"), "invalid_request"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "\"x\"", "100"), "invalid_request"},
                new String[] {"{}", "invalid_request"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "50", "10"), "invalid_setting_range"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "1.5", "100"), "invalid_setting_range"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "0", "1000001"), "invalid_setting_range"},
                // The current value is 10: a range that leaves it out is refused.
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "11", "100"), "invalid_setting_value"},
                new String[] {detailsBody("\"N\"", "null", "\"G\"", "\"min\"", "0", "9"), "invalid_setting_value"});
        for (String[] testCase : cases) {
            asAdmin(HttpMethod.PUT, "/api/admin/settings/" + KEY, testCase[0]).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(testCase[1]));
            assertThat(row(KEY)).as(testCase[0]).isEqualTo(before);
        }
        asAdmin(HttpMethod.PUT, "/api/admin/settings/qa_rule_missing", VALID_DETAILS).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("setting_not_found"));
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/qa_rule_missing/active", "{\"active\":false}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("setting_not_found"));
        for (String body : List.of("{}", "{\"active\":null}", "{\"active\":\"yes\"}", "[]")) {
            asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_request"));
        }
        assertThat(row(KEY)).isEqualTo(before);
    }

    // ---- the seven rules the system reads ----------------------------------------------------

    @Test
    void theSevenSystemRulesCannotBeDeactivatedOrReRangedButCanBeRenamedAndDescribed() throws Exception {
        for (String key : SYSTEM_KEYS) {
            asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + key + "/active", "{\"active\":false}")
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("setting_protected"));
        }
        assertSystemRulesUnchanged();

        // Same group, unit and range, new name and description: allowed.
        asAdmin(HttpMethod.PUT, "/api/admin/settings/shift_alert_minutes",
                detailsBody("\"Aviso editado\"", "\"Descripción editada\"", "\"Tablero\"", "\"min\"", "1", "120"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Aviso editado"))
                .andExpect(jsonPath("$.description").value("Descripción editada")).andExpect(jsonPath("$.system").value(true))
                .andExpect(jsonPath("$.value").value(15));
        // Anything else is protected: group, unit, minimum, maximum.
        for (String attempt : List.of(
                detailsBody("\"N\"", "null", "\"Otro\"", "\"min\"", "1", "120"),
                detailsBody("\"N\"", "null", "\"Tablero\"", "\"horas\"", "1", "120"),
                detailsBody("\"N\"", "null", "\"Tablero\"", "\"min\"", "0", "120"),
                detailsBody("\"N\"", "null", "\"Tablero\"", "\"min\"", "1", "121"))) {
            asAdmin(HttpMethod.PUT, "/api/admin/settings/shift_alert_minutes", attempt).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("setting_protected"));
        }
        assertThat(row("shift_alert_minutes").get("name")).isEqualTo("Aviso editado");
        assertThat(row("shift_alert_minutes").get("min_value")).isEqualTo(1);
        assertThat(row("shift_alert_minutes").get("max_value")).isEqualTo(120);
        assertThat(row("shift_alert_minutes").get("group_name")).isEqualTo("Tablero");
        // The grace period cannot be given a minimum of 0: pricing and billing need a positive value.
        asAdmin(HttpMethod.PUT, "/api/admin/settings/pricing_grace_period_minutes",
                detailsBody("\"N\"", "null", "\"Tiempo extra\"", "\"min\"", "0", "60")).andExpect(status().isConflict());
        // Sending active=true to a system rule changes nothing.
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/shift_alert_minutes/active", "{\"active\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    // ---- authorization -----------------------------------------------------------------------

    @Test
    void everyRoleExceptAdministratorIsForbiddenAndAnonymousIsUnauthorizedWithoutChangingAnything() throws Exception {
        createRule().andExpect(status().isCreated());
        Map<String, Object> before = row(KEY);
        List<String> tokens = new java.util.ArrayList<>();
        // Demo accounts from V23: manager, receptionist, housekeeper and kitchen.
        for (String username : List.of("gerente", "recep1m", "camarera1a", "cocina1")) {
            tokens.add(login(username, "AutoStay2026"));
        }
        tokens.add(null);

        for (String token : tokens) {
            int expected = token == null ? 401 : 403;
            send(HttpMethod.POST, "/api/admin/settings", token, createBody("qa_rule_two", "")).andExpect(status().is(expected));
            send(HttpMethod.PUT, "/api/admin/settings/" + KEY, token, VALID_DETAILS).andExpect(status().is(expected));
            send(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", token, "{\"active\":false}")
                    .andExpect(status().is(expected));
            send(HttpMethod.GET, "/api/admin/settings", token, null).andExpect(status().is(expected));
        }
        assertThat(exists("qa_rule_two")).isFalse();
        assertThat(row(KEY)).isEqualTo(before);
        assertSystemRulesUnchanged();
    }

    // ---- audit trail -------------------------------------------------------------------------

    @Test
    void creatingEditingAndDeactivatingARuleLeaveAuditRowsWithTheAdministrator() throws Exception {
        long lastAuditId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM audit_log", Long.class);
        int adminId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = 'admin'", Integer.class);

        createRule().andExpect(status().isCreated());
        asAdmin(HttpMethod.PUT, "/api/admin/settings/" + KEY, VALID_DETAILS).andExpect(status().isOk());
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", "{\"active\":false}").andExpect(status().isOk());
        // These four are rejected and must leave nothing behind.
        asAdmin(HttpMethod.PUT, "/api/admin/settings/" + KEY, "{}").andExpect(status().isBadRequest());
        createRule().andExpect(status().isConflict());
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/shift_alert_minutes/active", "{\"active\":false}")
                .andExpect(status().isConflict());
        asAdmin(HttpMethod.PUT, "/api/admin/settings/qa_rule_missing", VALID_DETAILS).andExpect(status().isNotFound());

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT operation, user_id, new_values->>'configuration_key' AS rule,
                       old_values->>'name' AS old_name, new_values->>'name' AS new_name,
                       old_values->>'active' AS old_active, new_values->>'active' AS new_active
                FROM audit_log
                WHERE id > ? AND table_name = 'system_configuration'
                ORDER BY id
                """, lastAuditId);
        assertThat(rows).hasSize(3);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("rule")).isEqualTo(KEY);
            assertThat(row.get("user_id")).isEqualTo(adminId);
        });
        assertThat(rows.get(0)).containsEntry("operation", "INSERT").containsEntry("new_name", "Regla QA");
        assertThat(rows.get(1)).containsEntry("operation", "UPDATE").containsEntry("old_name", "Regla QA")
                .containsEntry("new_name", "Nombre nuevo");
        assertThat(rows.get(2)).containsEntry("operation", "UPDATE").containsEntry("old_active", "true")
                .containsEntry("new_active", "false");
    }

    // ---- the rest of the system keeps reading what it always read ---------------------------

    @Test
    void managingRulesDoesNotChangeWhatPricingBillingReservationsAndTheBoardRead() throws Exception {
        String day = LocalDate.now().plusDays(1).toString();
        Map<String, Object> rate = jdbc.queryForMap("""
                SELECT r.room_type_id, r.stay_shift_id
                FROM rate r
                JOIN stay_shift s ON s.id = r.stay_shift_id AND s.code = '3H'
                JOIN overtime_rate o ON o.room_type_id = r.room_type_id
                WHERE r.valid_from <= CURRENT_DATE AND (r.valid_until IS NULL OR r.valid_until >= CURRENT_DATE)
                  AND o.valid_from <= CURRENT_DATE AND (o.valid_until IS NULL OR o.valid_until >= CURRENT_DATE)
                ORDER BY r.room_type_id LIMIT 1
                """);
        String quote = """
                {"roomTypeId":%s,"stayShiftId":%s,"checkIn":"%sT09:00:00","checkOut":"%sT12:40:00"}
                """.formatted(rate.get("room_type_id"), rate.get("stay_shift_id"), day, day);

        createRule().andExpect(status().isCreated());
        asAdmin(HttpMethod.PUT, "/api/admin/settings/" + KEY, VALID_DETAILS).andExpect(status().isOk());
        asAdmin(HttpMethod.PUT, "/api/admin/settings/pricing_grace_period_minutes",
                detailsBody("\"Otro nombre\"", "\"Otro texto\"", "\"Tiempo extra\"", "\"min\"", "1", "60")).andExpect(status().isOk());
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/" + KEY + "/active", "{\"active\":false}").andExpect(status().isOk());

        assertThat(configurationReader.requirePositiveInteger("shift_alert_minutes")).isEqualTo(15);
        assertThat(configurationReader.requirePositiveInteger("pricing_grace_period_minutes")).isEqualTo(10);
        assertThat(configurationReader.requirePositiveInteger("pricing_overtime_interval_minutes")).isEqualTo(15);
        assertThat(configurationReader.requirePositiveInteger("reservation_no_show_grace_period_minutes")).isEqualTo(20);
        assertThat(configurationReader.requirePercentage("reservation_deposit_percentage")).isEqualByComparingTo("30");
        assertThat(configurationReader.requirePercentage("monthly_visit_discount_percentage")).isEqualByComparingTo("10");
        assertThat(jdbc.queryForObject("SELECT fn_numeric_configuration('shift_alert_minutes')", Integer.class)).isEqualTo(15);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM v_room_board", Integer.class)).isNotNegative();
        // The 40-minute overtime of a 3-hour shift is still charged with the seeded 10-minute tolerance.
        asAdmin(HttpMethod.POST, "/api/pricing/quote", quote).andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeIntervals").value(3));
    }

    @Test
    void aRowInsertedWithoutANameIsNotARuleSoItIsNotListedOrEditable() throws Exception {
        // A setting inserted the old way (key and value only) is not a rule: it is not listed and cannot be edited.
        jdbc.update("INSERT INTO system_configuration (configuration_key, configuration_value) VALUES ('qa_rule_bare', '3')");

        assertThat(JsonPath.<List<String>>read(list(), "$[*].key")).hasSize(7).doesNotContain("qa_rule_bare");
        asAdmin(HttpMethod.PUT, "/api/admin/settings/qa_rule_bare", VALID_DETAILS).andExpect(status().isNotFound());
        asAdmin(HttpMethod.PATCH, "/api/admin/settings/qa_rule_bare/active", "{\"active\":false}").andExpect(status().isNotFound());
        asAdmin(HttpMethod.PUT, "/api/admin/settings", "{\"qa_rule_bare\":5}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_setting"));
        assertThat(row("qa_rule_bare").get("configuration_value")).isEqualTo("3");
    }

    // ---- documentation -----------------------------------------------------------------------

    @Test
    void theOpenApiDocumentDescribesTheRuleOperations() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].post.operationId").value("createAdminSetting"))
                .andExpect(jsonPath("$.paths['/api/admin/settings'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/settings'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/settings/{key}'].put.operationId").value("updateAdminSettingDetails"))
                .andExpect(jsonPath("$.paths['/api/admin/settings/{key}'].put.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/settings/{key}/active'].patch.operationId").value("setAdminSettingActive"))
                .andExpect(jsonPath("$.paths['/api/admin/settings/{key}/active'].patch.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.components.schemas.AdminSettingResponse.properties.system").exists())
                .andExpect(jsonPath("$.components.schemas.AdminSettingResponse.properties.group").exists());
    }
}
