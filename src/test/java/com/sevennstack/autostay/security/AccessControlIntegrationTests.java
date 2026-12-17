package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * EA-05 / criterion 2: access by role. Role x endpoint matrix, branch scoping, HEAD requests and a
 * canary that fails when a new /api endpoint is added without a role decision (the security chain
 * ends in anyRequest().authenticated(), which would silently allow every role, e.g. a housekeeper).
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccessControlIntegrationTests {
    private static final long MISSING_ID = 999_999L;
    private static final String QUOTE_BODY =
            "{\"roomTypeId\":1,\"stayShiftId\":1,\"checkIn\":\"2026-12-10T09:00:00\",\"checkOut\":\"2026-12-10T12:40:00\"}";
    private static final Set<Role> ANY_ROLE = EnumSet.allOf(Role.class);
    private static final Set<Role> ADMIN_ONLY = EnumSet.of(Role.ADMINISTRATOR);
    private static final Set<Role> READERS = EnumSet.of(Role.ADMINISTRATOR, Role.MANAGER, Role.RECEPTIONIST);

    /** Endpoints that are public or alter the caller's own token, handled outside the shared-token matrix. */
    private static final Set<String> SPECIAL = Set.of("POST /api/auth/login", "POST /api/auth/logout");

    record Endpoint(String method, String template, String body, Set<Role> allowed) {
        String path() {
            return template.replaceAll("\\{[^}]+}", Long.toString(MISSING_ID));
        }

        String key() {
            return method + " " + template;
        }

        @Override
        public String toString() {
            return key();
        }
    }

    static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint("GET", "/api/auth/me", null, ANY_ROLE),
            new Endpoint("POST", "/api/auth/activity", null, ANY_ROLE),
            new Endpoint("GET", "/api/rooms", null, READERS),
            new Endpoint("GET", "/api/branches", null, READERS),
            new Endpoint("GET", "/api/room-types", null, READERS),
            new Endpoint("GET", "/api/admin/users", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/users/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/users", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/users/{id}", "{}", ADMIN_ONLY),
            new Endpoint("PATCH", "/api/admin/users/{id}/active", "{}", ADMIN_ONLY),
            new Endpoint("DELETE", "/api/admin/users/{id}", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/rooms", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/rooms/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/rooms", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/rooms/{id}", "{}", ADMIN_ONLY),
            new Endpoint("PATCH", "/api/admin/rooms/{id}/active", "{}", ADMIN_ONLY),
            new Endpoint("DELETE", "/api/admin/rooms/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/rooms/{id}/maintenance", "{}", ADMIN_ONLY),
            new Endpoint("DELETE", "/api/admin/rooms/{id}/maintenance", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/branches", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/branches/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/branches", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/branches/{id}", "{}", ADMIN_ONLY),
            new Endpoint("DELETE", "/api/admin/branches/{id}", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/rates", null, ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/rates", "{}", ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/rates/catalog", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/rates/room-types/{roomTypeId}", null, ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/rates/room-types/{roomTypeId}", "{}", ADMIN_ONLY),
            // Only covered by anyRequest().authenticated(): the role check lives in PricingUseCase. A valid body is
            // needed here, otherwise bean validation answers 400 before the use case can say 403.
            new Endpoint("POST", "/api/pricing/quote", QUOTE_BODY, READERS));

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping;

    private Map<Role, String> tokens;

    @BeforeAll
    void seed() throws Exception {
        tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
    }

    static Stream<Endpoint> endpoints() {
        return ENDPOINTS.stream();
    }

    static Stream<Arguments> roleByEndpoint() {
        return ENDPOINTS.stream().flatMap(e -> Stream.of(Role.values()).map(r -> Arguments.of(r, e)));
    }

    static Stream<Arguments> roleByReaderHead() {
        return Stream.of("/api/rooms", "/api/branches", "/api/room-types")
                .flatMap(p -> Stream.of(Role.values()).map(r -> Arguments.of(r, p)));
    }

    @ParameterizedTest(name = "sin token: {0} -> 401")
    @MethodSource("endpoints")
    void requestsWithoutTokenAreUnauthorized(Endpoint endpoint) throws Exception {
        MockHttpServletResponse response = send(endpoint.method(), endpoint.path(), endpoint.body(), null);
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).doesNotContain("content");
    }

    @ParameterizedTest(name = "{0} en {1}")
    @MethodSource("roleByEndpoint")
    void eachRoleSeesOnlyWhatItIsAllowedTo(Role role, Endpoint endpoint) throws Exception {
        MockHttpServletResponse response = send(endpoint.method(), endpoint.path(), endpoint.body(), tokens.get(role));
        int status = response.getStatus();
        if (endpoint.allowed().contains(role)) {
            assertThat(status).as("%s should reach %s", role, endpoint).isNotIn(401, 403).isLessThan(500);
        } else {
            assertThat(status).as("%s must be denied on %s", role, endpoint).isEqualTo(403);
            // a denied role must not receive any data, only the error code
            assertThat(response.getContentAsString()).as("body for denied %s on %s", role, endpoint)
                    .doesNotContain("\"content\"", "\"fullName\"", "\"username\"");
        }
    }

    /**
     * The URL rule for readers only matches GET. HEAD falls through to anyRequest().authenticated(), so the
     * denial depends on the use case. This pins that the defence in depth really answers 403.
     */
    @ParameterizedTest(name = "HEAD {1} como {0}")
    @MethodSource("roleByReaderHead")
    void headRequestsAreDeniedLikeGetRequests(Role role, String path) throws Exception {
        int status = send("HEAD", path, null, tokens.get(role)).getStatus();
        if (READERS.contains(role)) {
            assertThat(status).isNotIn(401, 403).isLessThan(500);
        } else {
            assertThat(status).as("HEAD %s as %s", path, role).isEqualTo(403);
        }
    }

    @Test
    void receptionistIsConfinedToItsOwnBranch() throws Exception {
        String token = tokens.get(Role.RECEPTIONIST);
        assertThat(status(get("/api/rooms?branchId=2"), token)).isEqualTo(403);
        assertThat(status(get("/api/rooms?branchId=1"), token)).isEqualTo(200);
        var branches = mvc.perform(get("/api/branches").header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token)))
                .andReturn().getResponse();
        assertThat(branches.getStatus()).isEqualTo(200);
        assertThat(branches.getContentAsString()).contains("\"totalElements\":1").contains("QA Branch 1")
                .doesNotContain("QA Branch 2");
    }

    @Test
    void managerMayInspectAnotherBranchButNotAdministrate() throws Exception {
        String token = tokens.get(Role.MANAGER);
        assertThat(status(get("/api/rooms?branchId=2"), token)).isEqualTo(200);
        assertThat(status(get("/api/admin/rooms?branchId=2"), token)).isEqualTo(403);
    }

    /**
     * There is no income/revenue endpoint yet, so "a housekeeper asks for income directly" cannot be
     * tested against a real route. These guesses must never return data to a housekeeper or kitchen
     * account: today they are 404 (route absent); if a future module maps one of them without role
     * rules, the status becomes 200 and this test fails.
     */
    @ParameterizedTest(name = "{0} pide {1}")
    @MethodSource("incomeGuesses")
    void housekeepingAndKitchenNeverGetIncomeData(Role role, String path) throws Exception {
        MockHttpServletResponse response = send("GET", path, null, tokens.get(role));
        assertThat(response.getStatus()).as("%s on %s", role, path).isIn(403, 404);
        assertThat(response.getContentAsString()).doesNotContain("\"content\"", "total");
    }

    static Stream<Arguments> incomeGuesses() {
        return Stream.of(Role.HOUSEKEEPER, Role.KITCHEN).flatMap(r -> Stream.of(
                "/api/income", "/api/ingresos", "/api/reports/income", "/api/reporting/income",
                "/api/reports/ingresos", "/api/billing/payments", "/api/payments", "/api/admin/income")
                .map(p -> Arguments.of(r, p)));
    }

    @Test
    void everyApiEndpointHasAnExplicitRoleDecisionInThisMatrix() {
        Set<String> declared = new TreeSet<>(SPECIAL);
        ENDPOINTS.forEach(e -> declared.add(e.key()));
        Set<String> mapped = new TreeSet<>();
        handlerMapping.getHandlerMethods().keySet().forEach(info -> {
            if (info.getPathPatternsCondition() == null) {
                return;
            }
            for (String pattern : info.getPathPatternsCondition().getPatternValues()) {
                if (!pattern.startsWith("/api/")) {
                    continue;
                }
                var methods = info.getMethodsCondition().getMethods();
                if (methods.isEmpty()) {
                    mapped.add("ANY " + pattern);
                }
                methods.forEach(m -> mapped.add(m.name() + " " + pattern));
            }
        });
        // New endpoints land here: decide who may call them and add a row to ENDPOINTS above.
        assertThat(mapped).as("/api mappings in the application vs rows in the access matrix").isEqualTo(declared);
    }

    private int status(MockHttpServletRequestBuilder builder, String token) throws Exception {
        return mvc.perform(builder.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token)))
                .andReturn().getResponse().getStatus();
    }

    private MockHttpServletResponse send(String method, String path, String body, String token) throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), path);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token));
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn().getResponse();
    }
}
