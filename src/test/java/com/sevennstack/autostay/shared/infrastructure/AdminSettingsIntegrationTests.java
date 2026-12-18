package com.sevennstack.autostay.shared.infrastructure;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/admin/settings and the rule columns added by V26. Every other column and
 * reader of system_configuration must keep behaving as before.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local") // enables /v3/api-docs, like SwaggerIntegrationTests
@Import(TestcontainersConfiguration.class)
class AdminSettingsIntegrationTests {
    /** Same wording as the settings screen in the frontend (RulesAdminView.vue, field "help"). */
    private static final Map<String, String> FRONTEND_DESCRIPTIONS = Map.of(
            "pricing_grace_period_minutes",
            "Minutos después del fin del turno en los que todavía no se cobra tiempo extra.",
            "pricing_overtime_interval_minutes",
            "Pasada la tolerancia, el excedente se cobra en fracciones de este tamaño, redondeando hacia arriba.",
            "reservation_deposit_percentage",
            "Porcentaje del monto estimado que se cobra al reservar.",
            "reservation_no_show_grace_period_minutes",
            "Si el cliente no llega en estos minutos después de la hora pactada, la reserva se cancela y el anticipo se retiene.",
            "monthly_visit_discount_min_visits",
            "Número de visita en el mismo mes a partir del cual el cliente recibe el descuento.",
            "monthly_visit_discount_percentage",
            "Se aplica sobre el turno y el tiempo extra; los consumos no tienen descuento.",
            "shift_alert_minutes",
            "Minutos antes del fin del turno en que la habitación se marca en el tablero.");

    /** Values seeded by V13, V16 and V18. V26 must not change any of them. */
    private static final Map<String, Integer> SEEDED_VALUES = Map.of(
            "pricing_grace_period_minutes", 10,
            "pricing_overtime_interval_minutes", 15,
            "reservation_deposit_percentage", 30,
            "reservation_no_show_grace_period_minutes", 20,
            "monthly_visit_discount_min_visits", 5,
            "monthly_visit_discount_percentage", 10,
            "shift_alert_minutes", 15);

    /** The seven rules in screen order (V26 sort_order). */
    private static final List<String> KEYS_IN_ORDER = List.of(
            "pricing_grace_period_minutes",
            "pricing_overtime_interval_minutes",
            "reservation_deposit_percentage",
            "reservation_no_show_grace_period_minutes",
            "monthly_visit_discount_min_visits",
            "monthly_visit_discount_percentage",
            "shift_alert_minutes");

    /** Name, group, unit, min, max and reference the screen used to have fixed in the frontend. */
    private static final Map<String, String[]> SCREEN_METADATA = Map.of(
            "pricing_grace_period_minutes", new String[] {"Tolerancia al vencer el turno", "Tiempo extra", "min", "1", "60", "RN-02"},
            "pricing_overtime_interval_minutes", new String[] {"Fracción de cobro", "Tiempo extra", "min", "1", "60", "RN-02"},
            "reservation_deposit_percentage", new String[] {"Anticipo", "Reservas", "%", "0", "100", "RN-04"},
            "reservation_no_show_grace_period_minutes", new String[] {"Espera antes de liberar", "Reservas", "min", "1", "240", "RN-04"},
            "monthly_visit_discount_min_visits", new String[] {"Visita desde la que aplica", "Clientes frecuentes", "visita", "1", "100", "RN-07"},
            "monthly_visit_discount_percentage", new String[] {"Descuento", "Clientes frecuentes", "%", "0", "100", "RN-07"},
            "shift_alert_minutes", new String[] {"Aviso de turno por vencer", "Tablero", "min", "1", "120", "Módulo 3"});

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired SystemConfigurationReader configurationReader;
    @Autowired SystemConfigurationRepository configurationRepository;

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String listAsAdmin() throws Exception {
        return mvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + login("admin", "admin1234")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void administratorGetsEverySettingWithTheSameDescriptionTheFrontendShows() throws Exception {
        String body = listAsAdmin();

        assertThat(JsonPath.<List<String>>read(body, "$[*].key")).containsExactlyElementsOf(KEYS_IN_ORDER);
        for (String key : KEYS_IN_ORDER) {
            assertThat(JsonPath.<List<String>>read(body, "$[?(@.key=='" + key + "')].description"))
                    .as(key).containsExactly(FRONTEND_DESCRIPTIONS.get(key));
        }
    }

    @Test
    void keyAndValueKeepTheirContractAndTheSeededValuesAreUnchanged() throws Exception {
        String body = listAsAdmin();

        for (Map.Entry<String, Integer> seeded : SEEDED_VALUES.entrySet()) {
            List<Number> values = JsonPath.read(body, "$[?(@.key=='" + seeded.getKey() + "')].value");
            assertThat(values).as(seeded.getKey()).hasSize(1);
            assertThat(values.getFirst().intValue()).as(seeded.getKey()).isEqualTo(seeded.getValue());
        }
        // Each element has exactly the rule fields: nothing else leaks from the table (sort_order, ids...).
        List<Map<String, Object>> elements = JsonPath.read(body, "$");
        assertThat(elements).allSatisfy(element -> assertThat(element.keySet()).containsExactlyInAnyOrder(
                "key", "value", "description", "name", "group", "unit", "min", "max", "reference", "active", "system"));
    }

    @Test
    void everyRuleCarriesTheNameGroupUnitAndRangeTheScreenUsedToHardcode() throws Exception {
        String body = listAsAdmin();

        for (String key : KEYS_IN_ORDER) {
            String[] expected = SCREEN_METADATA.get(key);
            String path = "$[?(@.key=='" + key + "')]";
            assertThat(JsonPath.<List<String>>read(body, path + ".name")).as(key).containsExactly(expected[0]);
            assertThat(JsonPath.<List<String>>read(body, path + ".group")).as(key).containsExactly(expected[1]);
            assertThat(JsonPath.<List<String>>read(body, path + ".unit")).as(key).containsExactly(expected[2]);
            assertThat(JsonPath.<List<Integer>>read(body, path + ".min")).as(key).containsExactly(Integer.valueOf(expected[3]));
            assertThat(JsonPath.<List<Integer>>read(body, path + ".max")).as(key).containsExactly(Integer.valueOf(expected[4]));
            assertThat(JsonPath.<List<String>>read(body, path + ".reference")).as(key).containsExactly(expected[5]);
            assertThat(JsonPath.<List<Boolean>>read(body, path + ".active")).as(key).containsExactly(true);
            assertThat(JsonPath.<List<Boolean>>read(body, path + ".system")).as(key).containsExactly(true);
        }
    }

    @Test
    void theResponseIsNotCachedAndIsUtf8SoAccentsSurvive() throws Exception {
        mvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + login("admin", "admin1234")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$[?(@.key=='pricing_grace_period_minutes')].description")
                        .value(FRONTEND_DESCRIPTIONS.get("pricing_grace_period_minutes")));
    }

    @Test
    void everyRoleExceptAdministratorIsStillForbiddenAndAnonymousIsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/settings")).andExpect(status().isUnauthorized());
        // Demo accounts from V23: manager, receptionist, housekeeper and kitchen.
        for (String username : List.of("gerente", "recep1m", "camarera1a", "cocina1")) {
            String token = login(username, "AutoStay2026");
            mvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void aSettingWithoutDescriptionAnswersNullInsteadOfFailing() throws Exception {
        String original = jdbc.queryForObject(
                "SELECT description FROM system_configuration WHERE configuration_key = 'shift_alert_minutes'",
                String.class);
        try {
            jdbc.update("UPDATE system_configuration SET description = NULL WHERE configuration_key = 'shift_alert_minutes'");

            String body = listAsAdmin();
            assertThat(JsonPath.<List<Object>>read(body, "$[?(@.key=='shift_alert_minutes')].description"))
                    .containsExactly((Object) null);
            assertThat(JsonPath.<List<String>>read(body, "$[*].key")).hasSize(KEYS_IN_ORDER.size());
        } finally {
            jdbc.update("UPDATE system_configuration SET description = ? WHERE configuration_key = 'shift_alert_minutes'",
                    original);
        }
    }

    @Test
    void theOpenApiDocumentExposesTheDescriptionField() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.AdminSettingResponse.properties.description").exists())
                .andExpect(jsonPath("$.components.schemas.AdminSettingResponse.properties.key").exists())
                .andExpect(jsonPath("$.components.schemas.AdminSettingResponse.properties.value").exists());
    }

    // ---- the columns added by V26 ------------------------------------------------------------

    @Test
    void descriptionColumnIsAnOptionalVarchar255() {
        Map<String, Object> column = jdbc.queryForMap("""
                SELECT data_type, character_maximum_length, is_nullable
                FROM information_schema.columns
                WHERE table_name = 'system_configuration' AND column_name = 'description'
                """);
        assertThat(column.get("data_type")).isEqualTo("character varying");
        assertThat(((Number) column.get("character_maximum_length")).intValue()).isEqualTo(255);
        assertThat(column.get("is_nullable")).isEqualTo("YES");
    }

    @Test
    void everyKnownSettingIsDescribedAndTheValuesWereNotTouched() {
        for (String key : KEYS_IN_ORDER) {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT configuration_value, description FROM system_configuration WHERE configuration_key = ?", key);
            assertThat((String) row.get("description")).as(key).isEqualTo(FRONTEND_DESCRIPTIONS.get(key));
            assertThat(Integer.valueOf((String) row.get("configuration_value"))).as(key)
                    .isEqualTo(SEEDED_VALUES.get(key));
        }
    }

    @Test
    void aSettingCanStillBeInsertedWithoutADescription() {
        try {
            jdbc.update("INSERT INTO system_configuration (configuration_key, configuration_value) VALUES (?, ?)",
                    "qa_setting_without_description", "1");
            assertThat(jdbc.queryForObject(
                    "SELECT description FROM system_configuration WHERE configuration_key = ?",
                    String.class, "qa_setting_without_description")).isNull();
            // The upsert used by the billing tests (key + value only) must also keep working.
            jdbc.update("""
                    INSERT INTO system_configuration (configuration_key, configuration_value) VALUES (?, ?)
                    ON CONFLICT (configuration_key) DO UPDATE SET configuration_value = EXCLUDED.configuration_value
                    """, "qa_setting_without_description", "2");
        } finally {
            jdbc.update("DELETE FROM system_configuration WHERE configuration_key = ?", "qa_setting_without_description");
        }
    }

    // ---- readers of system_configuration are unaffected --------------------------------------

    @Test
    void theTypedReadersUsedByPricingBillingReservationsAndTheBoardStillWork() {
        assertThat(configurationReader.requirePositiveInteger("shift_alert_minutes")).isEqualTo(15);
        assertThat(configurationReader.requirePositiveInteger("pricing_grace_period_minutes")).isEqualTo(10);
        assertThat(configurationReader.requirePositiveInteger("pricing_overtime_interval_minutes")).isEqualTo(15);
        assertThat(configurationReader.requirePercentage("reservation_deposit_percentage")).isEqualByComparingTo("30");
        assertThat(configurationReader.requirePercentage("monthly_visit_discount_percentage")).isEqualByComparingTo("10");
        assertThat(configurationRepository.findValue("monthly_visit_discount_min_visits")).contains("5");
        assertThat(configurationRepository.findAll()).hasSizeGreaterThanOrEqualTo(KEYS_IN_ORDER.size());
    }

    @Test
    void theDatabaseFunctionAndBoardViewThatReadConfigurationStillWork() {
        assertThat(jdbc.queryForObject("SELECT fn_numeric_configuration('shift_alert_minutes')", Integer.class))
                .isEqualTo(15);
        // v_room_board uses fn_numeric_configuration('shift_alert_minutes'); it must still be queryable.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM v_room_board", Integer.class)).isNotNegative();
    }
}
