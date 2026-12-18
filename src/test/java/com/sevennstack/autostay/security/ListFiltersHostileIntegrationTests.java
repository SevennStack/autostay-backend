package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * EA-05 / criterion 1 for the list endpoints added after the second review (inventory, cash registers, charges,
 * reservations, orders, kitchen, housekeeping, products). Every filter of every list receives the hostile payloads
 * of {@link InputValidationIntegrationTests}. Oracle: never an unhandled exception (MockMvc rethrows them), never
 * 5xx, no internals in the body, no latency from an injected pg_sleep, and the tables keep their rows.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ListFiltersHostileIntegrationTests {
    private static final List<String> FILTERS = List.of("q", "sort", "direction", "status", "page", "size", "branchId",
            "productId", "roomId", "type", "from", "until", "to", "resolved", "lowStock", "active", "view", "kind",
            "housekeeperId", "taskId");
    private static final String[] LEAKS = {"Exception", "org.springframework", "org.postgresql", "at com.", "SQL",
            "PSQL", "stack", "trace", "password_hash", "$2a$"};

    /** (list endpoint, role allowed to read it). */
    static Stream<Arguments> lists() {
        return Stream.of(
                Arguments.of("/api/admin/inventory", Role.ADMINISTRATOR),
                Arguments.of("/api/admin/inventory/alerts", Role.ADMINISTRATOR),
                Arguments.of("/api/admin/inventory/movements", Role.ADMINISTRATOR),
                Arguments.of("/api/admin/products", Role.ADMINISTRATOR),
                Arguments.of("/api/admin/product-categories", Role.ADMINISTRATOR),
                Arguments.of("/api/admin/settings", Role.ADMINISTRATOR),
                Arguments.of("/api/catalog/products", Role.KITCHEN),
                Arguments.of("/api/kitchen/orders", Role.KITCHEN),
                Arguments.of("/api/orders", Role.RECEPTIONIST),
                Arguments.of("/api/reservations", Role.RECEPTIONIST),
                Arguments.of("/api/reservations", Role.MANAGER),
                Arguments.of("/api/cash-registers", Role.RECEPTIONIST),
                Arguments.of("/api/cash-registers", Role.MANAGER),
                Arguments.of("/api/charges", Role.RECEPTIONIST),
                Arguments.of("/api/charges", Role.MANAGER),
                Arguments.of("/api/cleaning-tasks", Role.MANAGER),
                Arguments.of("/api/fault-reports", Role.MANAGER),
                Arguments.of("/api/housekeepers", Role.MANAGER),
                Arguments.of("/api/cleaning-tasks/mine", Role.HOUSEKEEPER),
                Arguments.of("/api/fault-reports/mine", Role.HOUSEKEEPER),
                Arguments.of("/api/housekeeping/rooms", Role.HOUSEKEEPER),
                Arguments.of("/api/staff-shifts", Role.RECEPTIONIST),
                Arguments.of("/api/stay-shifts", Role.RECEPTIONIST),
                Arguments.of("/api/payment-methods", Role.RECEPTIONIST));
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private Map<Role, String> tokens;

    @BeforeAll
    void seed() throws Exception {
        tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
    }

    @ParameterizedTest(name = "{1} lee {0}")
    @MethodSource("lists")
    void everyFilterRejectsOrNeutralisesHostileValues(String endpoint, Role role) throws Exception {
        long rowsBefore = rows();
        for (String filter : FILTERS) {
            for (String value : InputValidationIntegrationTests.HOSTILE) {
                long started = System.nanoTime();
                MockHttpServletResponse response = mvc.perform(get(endpoint + "?" + filter + "={v}", value)
                                .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(tokens.get(role))))
                        .andReturn().getResponse();
                String where = endpoint + "?" + filter + "=" + value;
                assertThat(response.getStatus()).as(where).isBetween(200, 499).isNotIn(401);
                assertThat(response.getContentAsString()).as(where).doesNotContain(LEAKS);
                assertThat((System.nanoTime() - started) / 1_000_000).as("latency of " + where).isLessThan(4_000);
            }
        }
        assertThat(rows()).as("rows in the core tables after hostile filters on " + endpoint).isEqualTo(rowsBefore);
    }

    private long rows() {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM user_account) + (SELECT count(*) FROM branch) + (SELECT count(*) FROM charge)
                     + (SELECT count(*) FROM payment) + (SELECT count(*) FROM product) + (SELECT count(*) FROM audit_log)
                """, Long.class);
    }
}
