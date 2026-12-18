package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * EA-05 / criterion 1 for the pricing and branch endpoints added after the first review: invalid money,
 * percentages, lists and dates are rejected by the server, and hostile catalog filters never reach SQL.
 * Roles: administrators write rates and branches; receptionists, managers and administrators may quote.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PricingAndBranchValidationIntegrationTests {
    private static final String[] LEAKS = {"Exception", "org.springframework", "org.postgresql", "at com.", "SQL",
            "PSQL", "stack", "trace"};

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private String adminToken;
    private String receptionistToken;
    private long branches;

    @BeforeAll
    void seed() throws Exception {
        Map<Role, String> tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        adminToken = tokens.get(Role.ADMINISTRATOR);
        receptionistToken = tokens.get(Role.RECEPTIONIST);
        branches = jdbc.queryForObject("SELECT count(*) FROM branch", Long.class);
    }

    // ----------------------------------------------------------------------------------- PUT /api/admin/rates

    private static String ratesBody(String amount, String hourly, String isoDay, String percentage) {
        return "{\"rates\":[{\"roomTypeId\":1,\"stayShiftId\":1,\"amount\":" + amount + "}],"
                + "\"overtime\":[{\"roomTypeId\":1,\"hourlyAmount\":" + hourly + "}],"
                + "\"surchargeDays\":[{\"isoDay\":" + isoDay + ",\"percentage\":" + percentage + "}]}";
    }

    static Stream<Arguments> invalidRateBodies() {
        return Stream.of(
                Arguments.of("amount zero", ratesBody("0", "40", "1", "0")),
                Arguments.of("amount negative", ratesBody("-1", "40", "1", "0")),
                Arguments.of("amount below the minimum", ratesBody("0.001", "40", "1", "0")),
                Arguments.of("amount with 3 decimals", ratesBody("120.001", "40", "1", "0")),
                Arguments.of("amount with 9 integer digits", ratesBody("100000000", "40", "1", "0")),
                Arguments.of("amount with a giant exponent", ratesBody("1e999999999", "40", "1", "0")),
                Arguments.of("amount as text", ratesBody("\"abc\"", "40", "1", "0")),
                Arguments.of("amount null", ratesBody("null", "40", "1", "0")),
                Arguments.of("hourly amount zero", ratesBody("120", "0", "1", "0")),
                Arguments.of("hourly amount negative", ratesBody("120", "-40", "1", "0")),
                Arguments.of("iso day 0", ratesBody("120", "40", "0", "0")),
                Arguments.of("iso day 8", ratesBody("120", "40", "8", "0")),
                Arguments.of("percentage above 100", ratesBody("120", "40", "1", "100.01")),
                Arguments.of("percentage negative", ratesBody("120", "40", "1", "-0.01")),
                Arguments.of("percentage with exponent", ratesBody("120", "40", "1", "1E+2")),
                Arguments.of("empty rates list",
                        "{\"rates\":[],\"overtime\":[{\"roomTypeId\":1,\"hourlyAmount\":40}],\"surchargeDays\":[{\"isoDay\":1,\"percentage\":0}]}"),
                Arguments.of("null element in rates",
                        "{\"rates\":[null],\"overtime\":[{\"roomTypeId\":1,\"hourlyAmount\":40}],\"surchargeDays\":[{\"isoDay\":1,\"percentage\":0}]}"),
                Arguments.of("missing lists", "{}"),
                Arguments.of("room type id as sql", ratesBody("120", "40", "1", "0").replace("\"roomTypeId\":1,\"stayShiftId\"", "\"roomTypeId\":\"1 OR 1=1\",\"stayShiftId\"")),
                Arguments.of("duplicate surcharge days",
                        "{\"rates\":[{\"roomTypeId\":1,\"stayShiftId\":1,\"amount\":120}],\"overtime\":[{\"roomTypeId\":1,\"hourlyAmount\":40}],"
                                + "\"surchargeDays\":[{\"isoDay\":1,\"percentage\":0},{\"isoDay\":1,\"percentage\":5}]}"));
    }

    @ParameterizedTest(name = "PUT /api/admin/rates: {0}")
    @MethodSource("invalidRateBodies")
    void invalidRateBodiesAreRejectedWithoutTouchingTheCatalog(String name, String body) throws Exception {
        long ratesBefore = jdbc.queryForObject("SELECT count(*) FROM rate", Long.class);
        MockHttpServletResponse response = send(put("/api/admin/rates"), adminToken, body);
        assertThat(response.getStatus()).as(name).isBetween(400, 499);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM rate", Long.class)).isEqualTo(ratesBefore);
    }

    static Stream<Arguments> invalidRoomTypeBodies() {
        return Stream.of(
                Arguments.of("more than four shifts", "{\"rates\":[" + shift(1) + "," + shift(2) + "," + shift(3) + "," + shift(4)
                        + "," + shift(5) + "],\"hourlyAmount\":40}"),
                Arguments.of("unknown shift", "{\"rates\":[" + shift(99999) + "],\"hourlyAmount\":40}"),
                Arguments.of("negative hourly", "{\"rates\":[" + shift(1) + "],\"hourlyAmount\":-1}"),
                Arguments.of("empty rates", "{\"rates\":[],\"hourlyAmount\":40}"),
                Arguments.of("hourly missing", "{\"rates\":[" + shift(1) + "]}"));
    }

    private static String shift(int id) {
        return "{\"stayShiftId\":" + id + ",\"amount\":120}";
    }

    @ParameterizedTest(name = "PUT /api/admin/rates/room-types/1: {0}")
    @MethodSource("invalidRoomTypeBodies")
    void invalidRoomTypeRateBodiesAreRejected(String name, String body) throws Exception {
        MockHttpServletResponse response = send(put("/api/admin/rates/room-types/1"), adminToken, body);
        assertThat(response.getStatus()).as(name).isBetween(400, 499);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
    }

    // ------------------------------------------------------------------------ GET /api/admin/rates/catalog

    static Stream<Arguments> hostileCatalogFilters() {
        return Stream.of("roomTypeId", "stayShiftId", "kind", "asOfDate", "page", "size", "sort", "direction")
                .flatMap(f -> InputValidationIntegrationTests.HOSTILE.stream().map(v -> Arguments.of(f, v)));
    }

    @ParameterizedTest(name = "catalog {0}={1}")
    @MethodSource("hostileCatalogFilters")
    void hostileCatalogFiltersAreRejectedOrHarmless(String filter, String value) throws Exception {
        long started = System.nanoTime();
        MockHttpServletResponse response = mvc.perform(get("/api/admin/rates/catalog?" + filter + "={v}", value)
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(adminToken)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as("%s=%s", filter, value).isIn(200, 400);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
        assertThat((System.nanoTime() - started) / 1_000_000).as("pg_sleep injection").isLessThan(4_000);
    }

    // ------------------------------------------------------------------------------ /api/admin/branches

    static Stream<Arguments> invalidBranches() {
        String ok = "\"name\":\"QA Branch X\",\"address\":\"Fictional\",\"phone\":\"70000009\"";
        return Stream.of(
                Arguments.of("empty object", "{}"),
                Arguments.of("blank name", "{\"name\":\"   \",\"address\":\"A\",\"phone\":\"1\"}"),
                Arguments.of("name over 100", "{\"name\":\"" + "n".repeat(101) + "\",\"address\":\"A\",\"phone\":\"1\"}"),
                Arguments.of("address over 200", "{\"name\":\"N\",\"address\":\"" + "a".repeat(201) + "\",\"phone\":\"1\"}"),
                Arguments.of("phone over 20", "{\"name\":\"N\",\"address\":\"A\",\"phone\":\"" + "9".repeat(21) + "\"}"),
                Arguments.of("name null", "{\"name\":null,\"address\":\"A\",\"phone\":\"1\"}"),
                Arguments.of("name as array", "{\"name\":[\"x\"],\"address\":\"A\",\"phone\":\"1\"}"),
                Arguments.of("malformed json", "{" + ok));
    }

    @ParameterizedTest(name = "POST /api/admin/branches: {0}")
    @MethodSource("invalidBranches")
    void invalidBranchBodiesAreRejected(String name, String body) throws Exception {
        MockHttpServletResponse response = send(post("/api/admin/branches"), adminToken, body);
        assertThat(response.getStatus()).as(name).isEqualTo(400);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM branch", Long.class)).isEqualTo(branches);
    }

    @ParameterizedTest(name = "GET /api/branches q={0} as receptionist")
    @MethodSource("hostileBranchSearch")
    void receptionistBranchSearchStaysInsideItsOwnBranch(String value) throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/branches?q={v}", value)
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(receptionistToken)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isIn(200, 400);
        assertThat(response.getContentAsString()).doesNotContain("QA Branch 2");
    }

    static Stream<String> hostileBranchSearch() {
        return Stream.concat(Stream.of("QA", "Branch", "2", "%", "_"), InputValidationIntegrationTests.HOSTILE.stream());
    }

    // ------------------------------------------------------------------------------ POST /api/pricing/quote

    private static String quote(String checkIn, String checkOut) {
        return "{\"roomTypeId\":1,\"stayShiftId\":1,\"checkIn\":\"" + checkIn + "\",\"checkOut\":\"" + checkOut + "\"}";
    }

    static Stream<Arguments> invalidQuotes() {
        return Stream.of(
                Arguments.of("empty object", "{}"),
                Arguments.of("room type zero", quote("2026-12-10T09:00:00", "2026-12-10T12:40:00").replace("\"roomTypeId\":1", "\"roomTypeId\":0")),
                Arguments.of("room type as sql", quote("2026-12-10T09:00:00", "2026-12-10T12:40:00").replace("\"roomTypeId\":1", "\"roomTypeId\":\"1 OR 1=1\"")),
                Arguments.of("impossible date", quote("2026-13-45T25:61:00", "2026-12-10T12:40:00")),
                Arguments.of("date as sql", quote("' OR 1=1 --", "2026-12-10T12:40:00")),
                Arguments.of("checkOut before checkIn", quote("2026-12-10T12:40:00", "2026-12-10T09:00:00")),
                Arguments.of("date with offset", quote("2026-12-10T09:00:00+99:00", "2026-12-10T12:40:00")));
    }

    @ParameterizedTest(name = "quote: {0}")
    @MethodSource("invalidQuotes")
    void invalidQuotesAreRejected(String name, String body) throws Exception {
        MockHttpServletResponse response = send(post("/api/pricing/quote"), receptionistToken, body);
        assertThat(response.getStatus()).as(name).isBetween(400, 499);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
    }

    static Stream<Arguments> extremeQuotes() {
        return Stream.of(
                Arguments.of("year +999999999", quote("+999999999-12-31T23:00:00", "+999999999-12-31T23:30:00")),
                Arguments.of("year -999999999", quote("-999999999-01-01T00:00:00", "-999999999-01-01T00:30:00")),
                Arguments.of("year 0001", quote("0001-01-01T09:00:00", "0001-01-01T12:00:00")),
                Arguments.of("ten year stay", quote("2026-12-10T09:00:00", "2036-12-10T09:00:00")));
    }

    /**
     * H-14: dates far outside any real stay should be answered with a clean 4xx. Unhandled DateTimeException /
     * "date out of range" surface as 500 instead (GlobalExceptionHandler has no catch-all). Known gap: run with
     * -Dqa.knownGaps=true.
     */
    @ParameterizedTest(name = "quote extreme: {0}")
    @MethodSource("extremeQuotes")
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_extremeQuoteDatesAreRejectedCleanly(String name, String body) throws Exception {
        MockHttpServletResponse response = send(post("/api/pricing/quote"), receptionistToken, body);
        assertThat(response.getStatus()).as(name).isBetween(400, 499);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder builder, String token, String body)
            throws Exception {
        return mvc.perform(builder.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }
}
