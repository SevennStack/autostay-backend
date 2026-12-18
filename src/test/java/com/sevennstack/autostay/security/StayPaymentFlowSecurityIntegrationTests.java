package com.sevennstack.autostay.security;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * EA-05 criteria 4 and 5 on the real flow: check-in with a plate, board and reservation visibility by role,
 * check-out (charge + payment), void, cross-branch access. One ordered scenario sharing state, run against a
 * real Postgres (Testcontainers) and the real security chain with real bearer tokens.
 * Plates used here are fictional.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class StayPaymentFlowSecurityIntegrationTests {
    private static final String STAY_PLATE = "QAP1234";
    private static final String RESERVATION_PLATE = "QAR9876";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private Map<Role, String> tokens;
    private String receptionist2;
    private String manager2;
    private int receptionistId;
    private int registerId;
    private int stayRoomId;
    private int reservationRoomId;
    private int stayShiftId;
    private int stayId;
    private int chargeId;
    private int paymentId;
    private int reservationId;

    @BeforeAll
    void seed() throws Exception {
        tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        receptionist2 = SecurityFixture.addUserAndLogin(jdbc, passwords, mvc, Role.RECEPTIONIST, 2, "QaRecepcion2");
        manager2 = SecurityFixture.addUserAndLogin(jdbc, passwords, mvc, Role.MANAGER, 2, "QaGerente2");
        receptionistId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = ?", Integer.class,
                SecurityFixture.usernameOf(Role.RECEPTIONIST));
        stayShiftId = jdbc.queryForObject("SELECT id FROM stay_shift WHERE code = '3H'", Integer.class);
        int roomTypeId = jdbc.queryForObject("SELECT id FROM room_type ORDER BY id LIMIT 1", Integer.class);
        stayRoomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number) VALUES (1, ?, 'QA101', 'QG101')
                RETURNING id""", Integer.class, roomTypeId);
        reservationRoomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number) VALUES (1, ?, 'QA102', 'QG102')
                RETURNING id""", Integer.class, roomTypeId);
        int staffShiftId = jdbc.queryForObject("SELECT id FROM staff_shift ORDER BY id LIMIT 1", Integer.class);
        MockHttpServletResponse open = call(HttpMethod.POST, "/api/cash-registers", tokens.get(Role.RECEPTIONIST),
                "{\"staffShiftId\":" + staffShiftId + ",\"openingAmount\":0}");
        assertThat(open.getStatus()).as("open cash register: " + open.getContentAsString()).isEqualTo(201);
        registerId = JsonPath.read(open.getContentAsString(), "$.id");
    }

    // ----------------------------------------------------------------------- criterion 4: plate visibility

    @Test
    @Order(1)
    void checkInStoresThePlateAndNeverEchoesItBack() throws Exception {
        MockHttpServletResponse response = call(HttpMethod.POST, "/api/stays/check-in", tokens.get(Role.RECEPTIONIST),
                "{\"roomId\":" + stayRoomId + ",\"stayShiftId\":" + stayShiftId + ",\"licensePlate\":\"" + STAY_PLATE + "\"}");
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        assertThat(response.getContentAsString()).doesNotContain(STAY_PLATE);
        stayId = JsonPath.read(response.getContentAsString(), "$.stayId");
    }

    @Test
    @Order(2)
    void theBoardMasksThePlateForEveryRoleThatCanReadIt() throws Exception {
        for (Role role : List.of(Role.ADMINISTRATOR, Role.MANAGER, Role.RECEPTIONIST)) {
            MockHttpServletResponse response = call(HttpMethod.GET, "/api/rooms?branchId=1&size=100", tokens.get(role), null);
            assertThat(response.getStatus()).as(role.name()).isEqualTo(200);
            String body = response.getContentAsString();
            assertThat(body).as("board as %s must not contain the full plate", role).doesNotContain(STAY_PLATE);
            List<String> plates = JsonPath.read(body, "$.content[?(@.id==" + stayRoomId + ")].stay.plate");
            assertThat(plates).as("plate of the occupied room as %s", role).hasSize(1);
            assertThat(plates.getFirst()).as("masked plate as %s", role).contains("*").isNotEqualTo(STAY_PLATE);
        }
        for (Role role : List.of(Role.HOUSEKEEPER, Role.KITCHEN)) {
            assertThat(call(HttpMethod.GET, "/api/rooms?branchId=1", tokens.get(role), null).getStatus())
                    .as(role.name()).isEqualTo(403);
        }
    }

    @Test
    @Order(3)
    void theBoardSearchCannotBeUsedToFindAPlate() throws Exception {
        MockHttpServletResponse response = call(HttpMethod.GET, "/api/rooms?branchId=1&q=QAP", tokens.get(Role.RECEPTIONIST), null);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(response.getContentAsString(), "$.totalElements"))
                .as("q matches room or garage number only, never the plate").isZero();
    }

    @Test
    @Order(4)
    void reservationsShowTheFullPlateOnlyToReceptionAndManagement() throws Exception {
        String arrival = Instant.now().plus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();
        MockHttpServletResponse created = call(HttpMethod.POST, "/api/reservations", tokens.get(Role.RECEPTIONIST),
                "{\"roomId\":" + reservationRoomId + ",\"stayShiftId\":" + stayShiftId + ",\"expectedArrivalAt\":\"" + arrival
                        + "\",\"licensePlate\":\"" + RESERVATION_PLATE + "\",\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":"
                        + registerId + "}");
        assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
        reservationId = JsonPath.read(created.getContentAsString(), "$.id");
        for (Role role : List.of(Role.RECEPTIONIST, Role.MANAGER)) {
            MockHttpServletResponse one = call(HttpMethod.GET, "/api/reservations/" + reservationId, tokens.get(role), null);
            assertThat(one.getStatus()).as(role.name()).isEqualTo(200);
            assertThat((String) JsonPath.read(one.getContentAsString(), "$.plate")).isEqualTo(RESERVATION_PLATE);
        }
        for (Role role : List.of(Role.ADMINISTRATOR, Role.HOUSEKEEPER, Role.KITCHEN)) {
            MockHttpServletResponse denied = call(HttpMethod.GET, "/api/reservations/" + reservationId, tokens.get(role), null);
            assertThat(denied.getStatus()).as(role.name()).isEqualTo(403);
            assertThat(denied.getContentAsString()).doesNotContain(RESERVATION_PLATE);
        }
        // the other branch must not see it at all
        assertThat(call(HttpMethod.GET, "/api/reservations/" + reservationId, receptionist2, null).getStatus()).isEqualTo(404);
        assertThat(call(HttpMethod.GET, "/api/reservations/" + reservationId, manager2, null).getStatus()).isEqualTo(404);
    }

    @Test
    @Order(4)
    void theCheckoutPreviewShowsTheFullPlateOnlyToTheReceptionist() throws Exception {
        MockHttpServletResponse own = call(HttpMethod.GET, "/api/stays/" + stayId + "/checkout-preview",
                tokens.get(Role.RECEPTIONIST), null);
        assertThat(own.getStatus()).as(own.getContentAsString()).isEqualTo(200);
        assertThat((String) JsonPath.read(own.getContentAsString(), "$.plate")).isEqualTo(STAY_PLATE);
        for (Role role : List.of(Role.ADMINISTRATOR, Role.MANAGER, Role.HOUSEKEEPER, Role.KITCHEN)) {
            MockHttpServletResponse denied = call(HttpMethod.GET, "/api/stays/" + stayId + "/checkout-preview", tokens.get(role), null);
            assertThat(denied.getStatus()).as(role.name()).isEqualTo(403);
            assertThat(denied.getContentAsString()).as(role.name()).doesNotContain(STAY_PLATE);
        }
        for (String token : List.of(receptionist2, manager2)) {
            MockHttpServletResponse other = call(HttpMethod.GET, "/api/stays/" + stayId + "/checkout-preview", token, null);
            assertThat(other.getStatus()).isIn(403, 404);
            assertThat(other.getContentAsString()).doesNotContain(STAY_PLATE);
        }
    }

    @Test
    @Order(5)
    void thePlateNeverReachesTheAuditLogOrUnrelatedResponses() throws Exception {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log
                WHERE coalesce(old_values::text, '') LIKE ? OR coalesce(new_values::text, '') LIKE ?
                   OR coalesce(old_values::text, '') LIKE ? OR coalesce(new_values::text, '') LIKE ?
                """, Long.class, "%" + STAY_PLATE + "%", "%" + STAY_PLATE + "%", "%" + RESERVATION_PLATE + "%",
                "%" + RESERVATION_PLATE + "%")).as("plates found in audit_log").isZero();
        for (String path : List.of("/api/charges", "/api/cash-registers", "/api/payment-methods")) {
            assertThat(call(HttpMethod.GET, path, tokens.get(Role.MANAGER), null).getContentAsString())
                    .as(path).doesNotContain(STAY_PLATE, RESERVATION_PLATE);
        }
    }

    // ------------------------------------------------------------------------ criterion 5: trace and voids

    @Test
    @Order(10)
    void checkOutCreatesAChargeAndAPaymentAttributedToTheReceptionist() throws Exception {
        MockHttpServletResponse response = call(HttpMethod.POST, "/api/stays/" + stayId + "/check-out",
                tokens.get(Role.RECEPTIONIST), "{\"paymentMethodCode\":\"CASH\"}");
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        chargeId = jdbc.queryForObject("SELECT id FROM charge WHERE stay_id = ?", Integer.class, stayId);
        paymentId = jdbc.queryForObject("SELECT id FROM payment WHERE charge_id = ?", Integer.class, chargeId);
        for (String[] table : new String[][] {{"stay", Integer.toString(stayId)}, {"charge", Integer.toString(chargeId)},
                {"payment", Integer.toString(paymentId)}}) {
            List<Integer> actors = jdbc.queryForList(
                    "SELECT user_id FROM audit_log WHERE table_name = ? AND record_id = ?", Integer.class,
                    table[0], Long.parseLong(table[1]));
            assertThat(actors).as("audit rows for %s %s", table[0], table[1]).isNotEmpty()
                    .allSatisfy(actor -> assertThat(actor).as("actor of an audit row on " + table[0]).isEqualTo(receptionistId));
        }
        assertThat(jdbc.queryForObject("SELECT user_id FROM payment WHERE id = ?", Integer.class, paymentId))
                .isEqualTo(receptionistId);
    }

    @Test
    @Order(11)
    void voidingAPaymentIsAttributedAndKeepsTheRow() throws Exception {
        MockHttpServletResponse response = call(HttpMethod.POST, "/api/payments/" + paymentId + "/void",
                tokens.get(Role.RECEPTIONIST), null);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT voided FROM payment WHERE id = ?", Boolean.class, paymentId)).isTrue();
        Map<String, Object> audit = jdbc.queryForMap("""
                SELECT user_id, old_values ->> 'voided' AS old_voided, new_values ->> 'voided' AS new_voided
                FROM audit_log WHERE table_name = 'payment' AND record_id = ? AND operation = 'UPDATE' ORDER BY id DESC LIMIT 1
                """, paymentId);
        assertThat(audit.get("user_id")).as("who voided").isEqualTo(receptionistId);
        assertThat(audit.get("old_voided")).isEqualTo("false");
        assertThat(audit.get("new_voided")).isEqualTo("true");
        assertThat(call(HttpMethod.POST, "/api/payments/" + paymentId + "/void", receptionist2, null).getStatus())
                .as("another branch's receptionist voiding it again").isIn(403, 404, 409);
    }

    /** H-16: voiding the check-out payment leaves a COMPLETED stay with an ISSUED, unpaid charge and no way to collect. */
    @Test
    @Order(12)
    void voidingTheCheckoutPaymentLeavesTheChargeIssuedAndTheStayCompleted() throws Exception {
        assertThat(jdbc.queryForObject("SELECT status FROM charge WHERE id = ?", String.class, chargeId)).isEqualTo("ISSUED");
        assertThat(jdbc.queryForObject("SELECT status FROM stay WHERE id = ?", String.class, stayId)).isEqualTo("COMPLETED");
        MockHttpServletResponse again = call(HttpMethod.POST, "/api/payments/charges/" + chargeId,
                tokens.get(Role.RECEPTIONIST), "{\"amount\":1,\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":" + registerId + "}");
        assertThat(again.getStatus()).as("the balance can no longer be collected: " + again.getContentAsString())
                .isBetween(400, 499);
    }

    @Test
    @Order(13)
    void anotherBranchCannotReachTheCashRegisterOrThePayment() throws Exception {
        for (String token : List.of(receptionist2, manager2)) {
            assertThat(call(HttpMethod.GET, "/api/cash-registers/" + registerId, token, null).getStatus()).isIn(403, 404);
            assertThat(call(HttpMethod.GET, "/api/cash-registers/" + registerId + "/summary", token, null).getStatus()).isIn(403, 404);
            assertThat(call(HttpMethod.POST, "/api/cash-registers/" + registerId + "/close", token, "{\"declaredCash\":0}").getStatus())
                    .isIn(403, 404);
            assertThat(call(HttpMethod.GET, "/api/charges/" + chargeId, token, null).getStatus()).isIn(403, 404);
            assertThat(call(HttpMethod.GET, "/api/stays/" + stayId + "/orders", token, null).getStatus()).isIn(403, 404);
        }
    }

    /** H-17: the answer for a payment id depends on its state before the branch check, so it is an existence oracle. */
    @Test
    @Order(14)
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_voidingAnotherBranchsPaymentAnswersTheSameWhateverItsState() throws Exception {
        int existing = call(HttpMethod.POST, "/api/payments/" + paymentId + "/void", receptionist2, null).getStatus();
        int missing = call(HttpMethod.POST, "/api/payments/999999/void", receptionist2, null).getStatus();
        assertThat(existing).as("already-voided payment of branch 1 vs. a payment that does not exist").isEqualTo(missing);
    }

    /** H-16: a void should need a reason. Today the endpoint accepts no body and records none. */
    @Test
    @Order(15)
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_voidingAPaymentRequiresAReason() throws Exception {
        int freshPayment = paidStay("QA103", "QG103", "QAP5555");   // a payment that is not voided yet
        MockHttpServletResponse response = call(HttpMethod.POST, "/api/payments/" + freshPayment + "/void",
                tokens.get(Role.RECEPTIONIST), null);
        assertThat(response.getStatus()).as("void of a live payment without any reason").isBetween(400, 499);
    }

    /** H-19: a reservation years ahead locks the room (status RESERVED) until the no-show job frees it. */
    @Test
    @Order(16)
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_reservationsCannotBeCreatedYearsAhead() throws Exception {
        int roomTypeId = jdbc.queryForObject("SELECT id FROM room_type ORDER BY id LIMIT 1", Integer.class);
        int room = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number) VALUES (1, ?, 'QA104', 'QG104') RETURNING id
                """, Integer.class, roomTypeId);
        MockHttpServletResponse response = call(HttpMethod.POST, "/api/reservations", tokens.get(Role.RECEPTIONIST),
                "{\"roomId\":" + room + ",\"stayShiftId\":" + stayShiftId + ",\"expectedArrivalAt\":\"2100-01-01T10:00:00Z\","
                        + "\"anonymousCode\":\"QA0000000042\",\"paymentMethodCode\":\"CASH\",\"cashRegisterShiftId\":" + registerId + "}");
        String roomStatus = jdbc.queryForObject("SELECT status FROM room WHERE id = ?", String.class, room);
        assertThat(response.getStatus()).as("reservation for 2100-01-01 (room status afterwards: %s)", roomStatus)
                .isBetween(400, 499);
    }

    // ------------------------------------------------------------------------------------------- helpers

    /** New room, check-in with a plate and check-out paid in cash; returns the payment id. */
    private int paidStay(String number, String garage, String plate) throws Exception {
        int roomTypeId = jdbc.queryForObject("SELECT id FROM room_type ORDER BY id LIMIT 1", Integer.class);
        int room = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number) VALUES (1, ?, ?, ?) RETURNING id
                """, Integer.class, roomTypeId, number, garage);
        MockHttpServletResponse in = call(HttpMethod.POST, "/api/stays/check-in", tokens.get(Role.RECEPTIONIST),
                "{\"roomId\":" + room + ",\"stayShiftId\":" + stayShiftId + ",\"licensePlate\":\"" + plate + "\"}");
        assertThat(in.getStatus()).as(in.getContentAsString()).isEqualTo(201);
        int stay = JsonPath.read(in.getContentAsString(), "$.stayId");
        MockHttpServletResponse out = call(HttpMethod.POST, "/api/stays/" + stay + "/check-out",
                tokens.get(Role.RECEPTIONIST), "{\"paymentMethodCode\":\"CASH\"}");
        assertThat(out.getStatus()).as(out.getContentAsString()).isEqualTo(200);
        return jdbc.queryForObject("SELECT p.id FROM payment p JOIN charge c ON c.id = p.charge_id WHERE c.stay_id = ?",
                Integer.class, stay);
    }

    private MockHttpServletResponse call(HttpMethod method, String path, String token, String body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path)
                .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token));
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn().getResponse();
    }
}
