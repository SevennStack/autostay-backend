package com.sevennstack.autostay.security;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * EA-05 / criterion 1: the server rejects invalid input and queries are parameterised. Hostile values go into
 * every list filter (including sort/direction, which are the only dynamically built SQL fragments) and into the
 * create-user body. The oracle is: never 5xx, no internals in the body, no timing side effect, tables intact,
 * and injection payloads never widen a result set.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InputValidationIntegrationTests {
    static final List<String> HOSTILE = List.of(
            "' OR '1'='1", "\" OR \"\"=\"", "'; DROP TABLE user_account; --", "1; SELECT pg_sleep(5)--",
            "' UNION SELECT password_hash FROM user_account --", "id DESC; DROP TABLE branch", "name,(SELECT 1)",
            "%", "_", "\\", "%00", "${jndi:ldap://127.0.0.1/x}", "../../etc/passwd", "<script>alert(1)</script>");
    static final List<String> LIST_ENDPOINTS = List.of(
            "/api/admin/users", "/api/admin/rooms?branchId=1", "/api/branches", "/api/rooms?branchId=1");
    static final List<String> FILTERS = List.of(
            "q", "sort", "direction", "status", "roomTypeId", "branchId", "username", "role", "active", "page", "size");
    private static final String[] LEAKS = {"Exception", "org.springframework", "org.postgresql", "at com.", "SQL",
            "PSQL", "stack", "trace", "password_hash", "$2a$", "$2b$", "$2y$"};

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private String adminToken;
    private long users;
    private long branches;

    @BeforeAll
    void seed() throws Exception {
        Map<Role, String> tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        adminToken = tokens.get(Role.ADMINISTRATOR);
        users = userCount();
        branches = branchCount();
    }

    static Stream<Arguments> hostileFilters() {
        return LIST_ENDPOINTS.stream().flatMap(e -> FILTERS.stream()
                .flatMap(f -> HOSTILE.stream().map(v -> Arguments.of(e, f, v))));
    }

    @ParameterizedTest(name = "{0} {1}={2}")
    @MethodSource("hostileFilters")
    void hostileFilterValuesAreRejectedOrHarmless(String endpoint, String filter, String value) throws Exception {
        String url = endpoint + (endpoint.contains("?") ? "&" : "?") + filter + "={v}";
        long started = System.nanoTime();
        MockHttpServletResponse response = mvc.perform(get(url, value)
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(adminToken)))
                .andReturn().getResponse();
        long millis = (System.nanoTime() - started) / 1_000_000;
        String body = response.getContentAsString();

        assertThat(response.getStatus()).as("%s %s=%s", endpoint, filter, value).isIn(200, 400);
        assertThat(body).doesNotContain(LEAKS);
        assertThat(millis).as("pg_sleep injection would show as latency").isLessThan(4_000);
        if (response.getStatus() == 200 && filter.equals("q")) {
            // q is a bound, escaped literal: a payload matches nothing; injection would match everything
            int total = JsonPath.read(body, "$.totalElements");
            assertThat(total).as("q=%s must stay a literal substring", value).isZero();
        }
        assertThat(userCount()).isEqualTo(users);
        assertThat(branchCount()).isEqualTo(branches);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidUsers")
    void invalidCreateUserBodiesAreRejected(String name, String json) throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(name).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("invalid_request").doesNotContain(LEAKS);
        assertThat(userCount()).isEqualTo(users);
    }

    static Stream<Arguments> invalidUsers() {
        String ok = "\"fullName\":\"Fictional Person\",\"username\":\"qauser1\",\"password\":\""
                + SecurityFixture.PASSWORD + "\",\"role\":\"Camarera\",\"branchId\":1";
        return Stream.of(
                Arguments.of("empty object", "{}"),
                Arguments.of("json array", "[]"),
                Arguments.of("json null", "null"),
                Arguments.of("malformed json", "{\"fullName\":"),
                Arguments.of("short password", ok.replace(SecurityFixture.PASSWORD, "1234567")),
                Arguments.of("password over 72 chars", ok.replace(SecurityFixture.PASSWORD, "a".repeat(73))),
                Arguments.of("username with quote", ok.replace("qauser1", "qa'--")),
                Arguments.of("username too short", ok.replace("qauser1", "abc")),
                Arguments.of("username with space", ok.replace("qauser1", "qa user")),
                Arguments.of("unknown role", ok.replace("Camarera", "SuperAdmin")),
                Arguments.of("role in English code", ok.replace("Camarera", "HOUSEKEEPER")),
                Arguments.of("branch zero", ok.replace("\"branchId\":1", "\"branchId\":0")),
                Arguments.of("branch negative", ok.replace("\"branchId\":1", "\"branchId\":-1")),
                Arguments.of("branch as text", ok.replace("\"branchId\":1", "\"branchId\":\"1 OR 1=1\"")),
                Arguments.of("blank full name", ok.replace("Fictional Person", "   ")),
                Arguments.of("full name over 150 chars", ok.replace("Fictional Person", "x".repeat(151))));
    }

    @Test
    void unknownBodyFieldsCannotSetPrivilegedColumns() throws Exception {
        String json = """
                {"fullName":"Fictional Person","username":"qamass1","password":"12345678","role":"Camarera","branchId":1,
                 "id":424242,"active":false,"failedAttempts":0,"passwordHash":"attacker-controlled-hash",
                 "lockedUntil":null,"createdAt":"2000-01-01T00:00:00Z","roleId":1}
                """;
        MockHttpServletResponse response = mvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
        try {
            // Jackson may either ignore unknown properties (201) or reject them (400); what must never
            // happen is that they reach the database.
            assertThat(response.getStatus()).isIn(201, 400);
            if (response.getStatus() == 400) {
                assertThat(userCount()).isEqualTo(users);
                return;
            }
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT u.id, u.active, u.password_hash, u.created_at > now() - interval '1 hour' AS fresh, r.name AS role
                    FROM user_account u JOIN role r ON r.id = u.role_id WHERE u.username = 'qamass1'
                    """);
            assertThat(row.get("id")).isNotEqualTo(424242);
            assertThat(row.get("active")).isEqualTo(true);
            assertThat(row.get("fresh")).isEqualTo(true);
            assertThat(row.get("role")).isEqualTo("Camarera");
            assertThat((String) row.get("password_hash")).startsWith("$2").doesNotContain("attacker-controlled-hash");
            assertThat(response.getContentAsString()).doesNotContain("password");
        } finally {
            jdbc.update("DELETE FROM user_account WHERE username = 'qamass1'");
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedRequests")
    void protocolErrorsDoNotLeakInternals(String name, int expected, MockHttpServletRequestBuilder builder)
            throws Exception {
        MockHttpServletResponse response = mvc.perform(
                builder.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(adminToken)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(name).isEqualTo(expected);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
    }

    static Stream<Arguments> malformedRequests() {
        return Stream.of(
                Arguments.of("PATCH on a read-only collection", 405, patch("/api/branches")),
                Arguments.of("text/plain body", 415, post("/api/admin/users").contentType(MediaType.TEXT_PLAIN).content("x")),
                Arguments.of("non-numeric path id", 400, get("/api/admin/users/1 OR 1=1")),
                Arguments.of("negative path id", 400, get("/api/admin/users/-1")),
                Arguments.of("id overflowing int", 400, get("/api/admin/users/99999999999999999999")),
                Arguments.of("unknown route", 404, get("/api/does-not-exist")));
    }

    private long userCount() {
        return jdbc.queryForObject("SELECT count(*) FROM user_account", Long.class);
    }

    private long branchCount() {
        return jdbc.queryForObject("SELECT count(*) FROM branch", Long.class);
    }
}
