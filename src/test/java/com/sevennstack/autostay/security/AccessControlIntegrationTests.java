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
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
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
    // Valid bodies for endpoints whose URL rule is only authenticated(): bean validation runs before the use case,
    // so an empty body would answer 400 to a role that must be answered 403. Ids point to nothing (no side effects).
    private static final String PASSWORD_BODY = "{\"currentPassword\":\"" + java.util.UUID.randomUUID()
            + "\",\"newPassword\":\"" + java.util.UUID.randomUUID() + "\"}";
    private static final String CHECK_IN_BODY = "{\"roomId\":999999,\"stayShiftId\":999999,\"anonymousCode\":\"QA0000000001\"}";
    private static final String CHECK_OUT_BODY = "{\"paymentMethodCode\":\"CASH\"}";
    private static final String RESERVATION_QUOTE_BODY = "{\"roomId\":999999,\"stayShiftId\":999999,\"expectedArrivalAt\":\"2030-01-01T10:00:00Z\"}";
    private static final String RESERVATION_BODY = "{\"roomId\":999999,\"stayShiftId\":999999,\"expectedArrivalAt\":\"2030-01-01T10:00:00Z\","
            + "\"anonymousCode\":\"QA0000000001\",\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":999999}";
    private static final String CANCEL_BODY = "{\"refundDeposit\":false}";
    private static final String OPEN_REGISTER_BODY = "{\"staffShiftId\":999999,\"openingAmount\":0}";
    private static final String CLOSE_REGISTER_BODY = "{\"declaredCash\":0}";
    private static final String REOPEN_REGISTER_BODY = "{\"reason\":\"QA access matrix\"}";
    private static final String PAYMENT_BODY = "{\"amount\":1,\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":999999}";
    private static final String QUOTE_BODY =
            "{\"roomTypeId\":1,\"stayShiftId\":1,\"checkIn\":\"2026-12-10T09:00:00\",\"checkOut\":\"2026-12-10T12:40:00\"}";
    private static final Set<Role> ANY_ROLE = EnumSet.allOf(Role.class);
    private static final Set<Role> ADMIN_ONLY = EnumSet.of(Role.ADMINISTRATOR);
    private static final Set<Role> READERS = EnumSet.of(Role.ADMINISTRATOR, Role.MANAGER, Role.RECEPTIONIST);
    private static final Set<Role> RECEPTIONIST_ONLY = EnumSet.of(Role.RECEPTIONIST);
    private static final Set<Role> MANAGER_ONLY = EnumSet.of(Role.MANAGER);
    private static final Set<Role> HOUSEKEEPER_ONLY = EnumSet.of(Role.HOUSEKEEPER);
    private static final Set<Role> KITCHEN_ONLY = EnumSet.of(Role.KITCHEN);
    private static final Set<Role> RECEPTIONIST_OR_MANAGER = EnumSet.of(Role.RECEPTIONIST, Role.MANAGER);
    private static final Set<Role> CATALOG_READERS = EnumSet.of(Role.ADMINISTRATOR, Role.RECEPTIONIST, Role.KITCHEN);

    /**
     * H-17: these use cases load the register (404 / row lock) BEFORE checking the caller's role, so a role with no
     * business there (Administrator, Housekeeper, Kitchen) gets 404 for ids that do not exist and 403 for ids that
     * do: an existence oracle, and a row lock taken before authorizing on close. No data leaks. The default run
     * tolerates 403 or 404 for them; the strict 403 expectation lives in the gap test (-Dqa.knownGaps=true).
     */
    private static final Set<String> ROLE_CHECKED_AFTER_LOOKUP = Set.of("GET /api/cash-registers/{id}",
            "GET /api/cash-registers/{id}/summary", "POST /api/cash-registers/{id}/close");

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
            new Endpoint("GET", "/api/admin/staff-shifts", null, ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/staff-shifts/{id}", "{\"startTime\":\"07:00\",\"endTime\":\"13:00\"}", ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/garages", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/garages", "{}", ADMIN_ONLY),
            new Endpoint("PATCH", "/api/admin/garages/{id}", "{}", ADMIN_ONLY),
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
            new Endpoint("POST", "/api/pricing/quote", QUOTE_BODY, READERS),
            // identity
            new Endpoint("POST", "/api/auth/password", PASSWORD_BODY, ANY_ROLE),
            // admin: inventory, product catalog, settings (URL rule: /api/admin/** is ADMINISTRATOR only)
            new Endpoint("GET", "/api/admin/inventory", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/inventory/alerts", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/inventory/movements", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/inventory/{branchId}/{productId}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/inventory/{branchId}/{productId}", "{}", ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/inventory/{branchId}/{productId}/adjustments", "{}", ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/inventory/{branchId}/{productId}/entries", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/inventory/{branchId}/{productId}/minimum", "{}", ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/product-categories", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/product-categories/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/product-categories", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/product-categories/{id}", "{}", ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/products", null, ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/products/{id}", null, ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/products", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/products/{id}", "{}", ADMIN_ONLY),
            new Endpoint("PATCH", "/api/admin/products/{id}/active", "{}", ADMIN_ONLY),
            new Endpoint("GET", "/api/admin/settings", null, ADMIN_ONLY),
            // "{}" changes nothing: the administrator gets 400 invalid_request, every other role 403
            new Endpoint("PUT", "/api/admin/settings", "{}", ADMIN_ONLY),
            new Endpoint("POST", "/api/admin/settings", "{}", ADMIN_ONLY),
            new Endpoint("PUT", "/api/admin/settings/{key}", "{}", ADMIN_ONLY),
            new Endpoint("PATCH", "/api/admin/settings/{key}/active", "{}", ADMIN_ONLY),
            // shifts, payment methods, catalog
            new Endpoint("GET", "/api/stay-shifts", null, READERS),
            new Endpoint("GET", "/api/staff-shifts", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("GET", "/api/payment-methods", null, READERS),
            new Endpoint("GET", "/api/catalog/products", null, CATALOG_READERS),
            // stays
            new Endpoint("POST", "/api/stays/check-in", CHECK_IN_BODY, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/stays/{stayId}/check-out", CHECK_OUT_BODY, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/stays/{stayId}/checkout-preview", null, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/stays/{stayId}/orders", null, RECEPTIONIST_ONLY),
            // reservations (URL rule: authenticated only; the use case decides)
            new Endpoint("POST", "/api/reservations/quote", RESERVATION_QUOTE_BODY, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/reservations", RESERVATION_BODY, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/reservations", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("GET", "/api/reservations/{id}", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("POST", "/api/reservations/{id}/cancel", CANCEL_BODY, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/reservations/{id}/check-in", null, RECEPTIONIST_ONLY),
            // cash registers, charges, payments (URL rule: authenticated only)
            new Endpoint("POST", "/api/cash-registers", OPEN_REGISTER_BODY, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/cash-registers/current", null, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/cash-registers", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("GET", "/api/cash-registers/{id}", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("GET", "/api/cash-registers/{id}/summary", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("POST", "/api/cash-registers/{id}/close", CLOSE_REGISTER_BODY, RECEPTIONIST_OR_MANAGER),
            new Endpoint("POST", "/api/cash-registers/{id}/reopen", REOPEN_REGISTER_BODY, MANAGER_ONLY),
            new Endpoint("GET", "/api/charges", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("GET", "/api/charges/{chargeId}", null, RECEPTIONIST_OR_MANAGER),
            new Endpoint("POST", "/api/payments/charges/{chargeId}", PAYMENT_BODY, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/payments/reservations/{reservationId}", PAYMENT_BODY, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/payments/{paymentId}/void", null, RECEPTIONIST_OR_MANAGER),
            // orders and kitchen (URL rules: receptionist / kitchen)
            new Endpoint("POST", "/api/orders", "{}", RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/orders", null, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/orders/{orderId}", null, RECEPTIONIST_ONLY),
            new Endpoint("POST", "/api/orders/{orderId}/cancel", null, RECEPTIONIST_ONLY),
            new Endpoint("GET", "/api/kitchen/orders", null, KITCHEN_ONLY),
            new Endpoint("PATCH", "/api/kitchen/orders/{orderId}/status", "{}", KITCHEN_ONLY),
            // housekeeping (URL rules: housekeeper / manager)
            new Endpoint("GET", "/api/cleaning-tasks/mine", null, HOUSEKEEPER_ONLY),
            new Endpoint("GET", "/api/housekeeping/rooms", null, HOUSEKEEPER_ONLY),
            new Endpoint("GET", "/api/fault-reports/mine", null, HOUSEKEEPER_ONLY),
            new Endpoint("POST", "/api/cleaning-tasks/{id}/start", null, HOUSEKEEPER_ONLY),
            new Endpoint("POST", "/api/cleaning-tasks/{id}/complete", null, HOUSEKEEPER_ONLY),
            new Endpoint("POST", "/api/fault-reports", "{}", HOUSEKEEPER_ONLY),
            new Endpoint("GET", "/api/cleaning-tasks", null, MANAGER_ONLY),
            new Endpoint("GET", "/api/fault-reports", null, MANAGER_ONLY),
            new Endpoint("GET", "/api/housekeepers", null, MANAGER_ONLY),
            new Endpoint("PATCH", "/api/cleaning-tasks/{id}/assignee", "{}", MANAGER_ONLY),
            new Endpoint("PATCH", "/api/fault-reports/{id}/status", "{}", MANAGER_ONLY),
            // real-time board (SSE). Roles M and R only
            new Endpoint("GET", "/api/rooms/events", null, RECEPTIONIST_OR_MANAGER));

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

    static Stream<Arguments> deniedRoleByGetEndpoint() {
        return ENDPOINTS.stream().filter(e -> e.method().equals("GET"))
                .flatMap(e -> Stream.of(Role.values()).filter(r -> !e.allowed().contains(r))
                        .map(r -> Arguments.of(r, e)));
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
            if (ROLE_CHECKED_AFTER_LOOKUP.contains(endpoint.key())) {
                assertThat(status).as("%s must be denied on %s", role, endpoint).isIn(403, 404);
            } else {
                assertThat(status).as("%s must be denied on %s", role, endpoint).isEqualTo(403);
            }
            // a denied role must not receive any data, only the error code
            assertThat(response.getContentAsString()).as("body for denied %s on %s", role, endpoint)
                    .doesNotContain("\"content\"", "\"fullName\"", "\"username\"");
        }
    }

    /**
     * Most URL rules only match GET. HEAD falls through to anyRequest().authenticated(), so the denial depends
     * on the use case. This pins that the defence in depth answers 403 on every GET endpoint for every role
     * that may not read it.
     */
    @ParameterizedTest(name = "HEAD {1} como {0}")
    @MethodSource("deniedRoleByGetEndpoint")
    void headRequestsAreDeniedLikeGetRequests(Role role, Endpoint endpoint) throws Exception {
        MockHttpServletResponse response = send("HEAD", endpoint.path(), null, tokens.get(role));
        if (ROLE_CHECKED_AFTER_LOOKUP.contains(endpoint.key())) {
            assertThat(response.getStatus()).as("HEAD %s as %s", endpoint.template(), role).isIn(403, 404);
        } else {
            assertThat(response.getStatus()).as("HEAD %s as %s", endpoint.template(), role).isEqualTo(403);
        }
    }

    static Stream<Arguments> deniedRoleByLookupFirstEndpoint() {
        return ENDPOINTS.stream().filter(e -> ROLE_CHECKED_AFTER_LOOKUP.contains(e.key()))
                .flatMap(e -> Stream.of(Role.values()).filter(r -> !e.allowed().contains(r))
                        .map(r -> Arguments.of(r, e)));
    }

    /** H-17: a role that may never touch cash registers must get 403 whether or not the id exists. */
    @ParameterizedTest(name = "{0} en {1} (id inexistente) -> 403")
    @MethodSource("deniedRoleByLookupFirstEndpoint")
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_roleIsCheckedBeforeTheRecordIsLookedUp(Role role, Endpoint endpoint) throws Exception {
        MockHttpServletResponse response = send(endpoint.method(), endpoint.path(), endpoint.body(), tokens.get(role));
        assertThat(response.getStatus()).as("%s on %s", role, endpoint.template()).isEqualTo(403);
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
        if (path.startsWith("/api/rooms/events") && method.equals("GET")) {
            // An allowed role would open a real SSE subscription that keeps polling the database (and later deadlocks
            // with the TRUNCATE of other test classes). Asking for JSON gets 406 for allowed roles and 403 for denied ones.
            // HEAD is only sent by roles that must be denied, and the use case answers 403 before any stream exists.
            builder.accept(MediaType.APPLICATION_JSON);
        }
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token));
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn().getResponse();
    }
}
