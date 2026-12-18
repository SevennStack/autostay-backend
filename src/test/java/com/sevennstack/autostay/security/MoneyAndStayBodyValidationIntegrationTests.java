package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * EA-05 / criterion 1 for the write endpoints that move money or identify customers: payments, cash registers,
 * orders, check-in. Invalid amounts, text limits and hostile identifiers must be rejected by the server (400) and
 * must not create rows. The unrestricted anonymousCode alphabet is recorded as a known gap (H-20).
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MoneyAndStayBodyValidationIntegrationTests {
    private static final String[] LEAKS = {"Exception", "org.springframework", "org.postgresql", "at com.", "SQL", "PSQL"};
    private static final String PAYMENT_OK = "\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":1";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private Map<Role, String> tokens;
    private final java.util.concurrent.atomic.AtomicInteger roomCounter = new java.util.concurrent.atomic.AtomicInteger();
    private int stayShiftId;

    @BeforeAll
    void seed() throws Exception {
        tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        stayShiftId = jdbc.queryForObject("SELECT id FROM stay_shift WHERE code = '3H'", Integer.class);
    }

    private static String payment(String amount) {
        return "{\"amount\":" + amount + "," + PAYMENT_OK + "}";
    }

    /** (name, method, path, role, body): every one must be answered 400 without side effects. */
    static Stream<Arguments> invalidBodies() {
        String charge = "/api/payments/charges/1";
        String open = "/api/cash-registers";
        return Stream.of(
                Arguments.of("payment amount 0", charge, Role.RECEPTIONIST, payment("0")),
                Arguments.of("payment amount negative", charge, Role.RECEPTIONIST, payment("-1")),
                Arguments.of("payment amount 3 decimals", charge, Role.RECEPTIONIST, payment("1.001")),
                Arguments.of("payment amount 9 integer digits", charge, Role.RECEPTIONIST, payment("100000000")),
                Arguments.of("payment amount exponent", charge, Role.RECEPTIONIST, payment("1e999999999")),
                Arguments.of("payment amount text", charge, Role.RECEPTIONIST, payment("\"abc\"")),
                Arguments.of("payment amount null", charge, Role.RECEPTIONIST, payment("null")),
                Arguments.of("payment method blank", charge, Role.RECEPTIONIST,
                        "{\"amount\":1,\"paymentMethodCode\":\"  \",\"cashRegisterShiftId\":1}"),
                Arguments.of("payment method 16 chars", charge, Role.RECEPTIONIST,
                        "{\"amount\":1,\"paymentMethodCode\":\"ABCDEFGHIJKLMNOP\",\"cashRegisterShiftId\":1}"),
                Arguments.of("payment register id 0", charge, Role.RECEPTIONIST,
                        "{\"amount\":1,\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":0}"),
                Arguments.of("payment register id as sql", charge, Role.RECEPTIONIST,
                        "{\"amount\":1,\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":\"1 OR 1=1\"}"),
                Arguments.of("reservation payment amount negative", "/api/payments/reservations/1", Role.RECEPTIONIST, payment("-5")),
                Arguments.of("open register negative opening", open, Role.RECEPTIONIST, "{\"staffShiftId\":1,\"openingAmount\":-1}"),
                Arguments.of("open register huge opening", open, Role.RECEPTIONIST, "{\"staffShiftId\":1,\"openingAmount\":100000000}"),
                Arguments.of("open register 3 decimals", open, Role.RECEPTIONIST, "{\"staffShiftId\":1,\"openingAmount\":0.001}"),
                Arguments.of("open register shift 0", open, Role.RECEPTIONIST, "{\"staffShiftId\":0,\"openingAmount\":0}"),
                Arguments.of("close register negative cash", "/api/cash-registers/1/close", Role.RECEPTIONIST, "{\"declaredCash\":-1}"),
                Arguments.of("close register exponent", "/api/cash-registers/1/close", Role.RECEPTIONIST, "{\"declaredCash\":1e999999999}"),
                Arguments.of("close register comment 501 chars", "/api/cash-registers/1/close", Role.RECEPTIONIST,
                        "{\"declaredCash\":0,\"closingComment\":\"" + "c".repeat(501) + "\"}"),
                Arguments.of("reopen register blank reason", "/api/cash-registers/1/reopen", Role.MANAGER, "{\"reason\":\"   \"}"),
                Arguments.of("reopen register reason 501 chars", "/api/cash-registers/1/reopen", Role.MANAGER,
                        "{\"reason\":\"" + "r".repeat(501) + "\"}"),
                Arguments.of("order without items", "/api/orders", Role.RECEPTIONIST, "{\"stayId\":1,\"items\":[]}"),
                Arguments.of("order stay 0", "/api/orders", Role.RECEPTIONIST, "{\"stayId\":0,\"items\":[{\"productId\":1,\"quantity\":1}]}"),
                Arguments.of("order quantity 0", "/api/orders", Role.RECEPTIONIST, "{\"stayId\":1,\"items\":[{\"productId\":1,\"quantity\":0}]}"),
                Arguments.of("order quantity negative", "/api/orders", Role.RECEPTIONIST, "{\"stayId\":1,\"items\":[{\"productId\":1,\"quantity\":-3}]}"),
                Arguments.of("order quantity overflows int", "/api/orders", Role.RECEPTIONIST,
                        "{\"stayId\":1,\"items\":[{\"productId\":1,\"quantity\":2147483648}]}"),
                Arguments.of("order null item", "/api/orders", Role.RECEPTIONIST, "{\"stayId\":1,\"items\":[null]}"),
                Arguments.of("check-in plate 11 chars", "/api/stays/check-in", Role.RECEPTIONIST,
                        "{\"roomId\":1,\"stayShiftId\":1,\"licensePlate\":\"ABCDEFGHIJK\"}"),
                Arguments.of("check-in anonymous code 13 chars", "/api/stays/check-in", Role.RECEPTIONIST,
                        "{\"roomId\":1,\"stayShiftId\":1,\"anonymousCode\":\"ABCDEFGHIJKLM\"}"),
                Arguments.of("check-in room as sql", "/api/stays/check-in", Role.RECEPTIONIST,
                        "{\"roomId\":\"1 OR 1=1\",\"stayShiftId\":1,\"licensePlate\":\"ABC123\"}"),
                Arguments.of("reservation arrival not a date", "/api/reservations", Role.RECEPTIONIST,
                        "{\"roomId\":1,\"stayShiftId\":1,\"expectedArrivalAt\":\"manana\",\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":1}"),
                Arguments.of("reservation method blank", "/api/reservations", Role.RECEPTIONIST,
                        "{\"roomId\":1,\"stayShiftId\":1,\"expectedArrivalAt\":\"2030-01-01T10:00:00Z\",\"paymentMethodCode\":\"\",\"cashRegisterShiftId\":1}"),
                Arguments.of("reservation refund negative", "/api/reservations/1/cancel", Role.RECEPTIONIST,
                        "{\"refundDeposit\":true,\"refundAmount\":-1}"),
                Arguments.of("reservation cancel without flag", "/api/reservations/1/cancel", Role.RECEPTIONIST, "{}"),
                Arguments.of("password change without fields", "/api/auth/password", Role.HOUSEKEEPER, "{}"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    void invalidBodiesAreRejectedByTheServer(String name, String path, Role role, String body) throws Exception {
        long rows = rows();
        MockHttpServletResponse response = mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION,
                        SecurityFixture.bearer(tokens.get(role))).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(name + ": " + response.getContentAsString()).isEqualTo(400);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
        assertThat(rows()).as("rows after rejected " + name).isEqualTo(rows);
    }

    @ParameterizedTest(name = "check-in plate {0}")
    @MethodSource("hostilePlates")
    void hostilePlatesAreRejectedByTheUseCase(String plate) throws Exception {
        MockHttpServletResponse response = checkIn(plate, null);
        assertThat(response.getStatus()).as("plate '%s': %s", plate, response.getContentAsString()).isEqualTo(400);
        assertThat(response.getContentAsString()).doesNotContain(LEAKS);
    }

    static Stream<String> hostilePlates() {
        return Stream.of("' OR 1=1--", "<b>x</b>", "AB 123", "A", "..%2F..%2F", "%00%00%00", "‮abc12");
    }

    /** H-20: anonymousCode is free text (only @Size 12): markup and any character are stored as customer identity. */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_anonymousCodeIsRestrictedToASafeAlphabet() throws Exception {
        MockHttpServletResponse response = checkIn(null, "<b>x</b>");
        assertThat(response.getStatus()).as("check-in with anonymousCode '<b>x</b>': " + response.getContentAsString())
                .isBetween(400, 499);
    }

    /**
     * The DTO has no @Size/@Max on items or quantity, but the use case does bound them: 1001 lines or a quantity of
     * 2147483647 answer 400 before any lookup. This pins that defence so it is not lost in a refactor.
     */
    @Test
    void orderSizeIsBoundedByTheUseCase() throws Exception {
        String items = IntStream.range(0, 1001).mapToObj(i -> "{\"productId\":1,\"quantity\":1}")
                .collect(Collectors.joining(","));
        MockHttpServletResponse many = mvc.perform(post("/api/orders").header(HttpHeaders.AUTHORIZATION,
                        SecurityFixture.bearer(tokens.get(Role.RECEPTIONIST))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stayId\":999999,\"items\":[" + items + "]}")).andReturn().getResponse();
        assertThat(many.getStatus()).as("order with 1001 lines is rejected by validation (400), not by lookup (404)")
                .isEqualTo(400);
        MockHttpServletResponse huge = mvc.perform(post("/api/orders").header(HttpHeaders.AUTHORIZATION,
                        SecurityFixture.bearer(tokens.get(Role.RECEPTIONIST))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stayId\":999999,\"items\":[{\"productId\":1,\"quantity\":2147483647}]}")).andReturn().getResponse();
        assertThat(huge.getStatus()).as("quantity 2147483647 is rejected by validation (400), not by lookup (404)")
                .isEqualTo(400);
    }

    /** Every call gets its own free room: a successful check-in must never turn a later 4xx check into a vacuous pass. */
    private MockHttpServletResponse checkIn(String plate, String code) throws Exception {
        int n = roomCounter.incrementAndGet();
        int freeRoom = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number)
                VALUES (1, (SELECT min(id) FROM room_type), ?, ?) RETURNING id
                """, Integer.class, "QC" + n, "QCG" + n);
        String body = "{\"roomId\":" + freeRoom + ",\"stayShiftId\":" + stayShiftId
                + (plate == null ? "" : ",\"licensePlate\":\"" + plate.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                + (code == null ? "" : ",\"anonymousCode\":\"" + code + "\"") + "}";
        return mvc.perform(post("/api/stays/check-in").header(HttpHeaders.AUTHORIZATION,
                        SecurityFixture.bearer(tokens.get(Role.RECEPTIONIST))).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andReturn().getResponse();
    }

    private long rows() {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM stay) + (SELECT count(*) FROM charge) + (SELECT count(*) FROM payment)
                     + (SELECT count(*) FROM customer) + (SELECT count(*) FROM customer_order) + (SELECT count(*) FROM reservation)
                     + (SELECT count(*) FROM cash_register_shift) + (SELECT count(*) FROM audit_log)
                """, Long.class);
    }
}
