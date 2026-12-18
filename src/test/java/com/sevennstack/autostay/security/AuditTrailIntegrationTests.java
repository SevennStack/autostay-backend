package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.billing.application.usecase.BillingUseCase;
import com.sevennstack.autostay.billing.domain.dto.CreateChargeCommand;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * EA-05 / criterion 5: every money movement leaves a trace, voids included.
 *
 * <p>The first group verifies what the V15 database controls guarantee today and must stay green. The
 * second group is the set of known gaps recorded as H-04 in EA-05: it states the control we WANT and is only
 * executed with {@code -Dqa.knownGaps=true}, so the default build stays green. Re-run with that flag on every
 * re-test; a test turning green means the gap was fixed.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuditTrailIntegrationTests {
    private static final ZoneId BUSINESS_TIME_ZONE = ZoneId.of("America/Guatemala");
    private static final Instant CHECK_IN = LocalDateTime.of(2026, 5, 10, 10, 0)
            .atZone(BUSINESS_TIME_ZONE).toInstant();
    private static final Instant SCHEDULED_END = CHECK_IN.plus(Duration.ofHours(3));

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;
    @Autowired MockMvc mvc;
    @Autowired BillingUseCase billing;
    @Autowired PlatformTransactionManager transactionManager;

    private int receptionistId;
    private int cashRegisterShiftId;
    private int paymentMethodId;
    private int customerId;
    private int roomId;
    private int stayShiftId;
    private int rateId;
    private int overtimeRateId;
    private int branchId;
    private int administratorId;
    private String administratorToken;
    private final AtomicInteger roomCounter = new AtomicInteger();
    private final AtomicInteger priceCounter = new AtomicInteger();

    @BeforeAll
    void seed() throws Exception {
        Map<Role, String> tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        administratorToken = tokens.get(Role.ADMINISTRATOR);
        administratorId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = ?", Integer.class,
                SecurityFixture.usernameOf(Role.ADMINISTRATOR));
        receptionistId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = ?", Integer.class,
                SecurityFixture.usernameOf(Role.RECEPTIONIST));
        branchId = 1;
        int staffShiftId = jdbc.queryForObject(
                "INSERT INTO staff_shift (name, start_time, end_time) VALUES ('QA', '08:00', '16:00') RETURNING id",
                Integer.class);
        cashRegisterShiftId = jdbc.queryForObject("""
                INSERT INTO cash_register_shift (branch_id, user_id, staff_shift_id) VALUES (?, ?, ?) RETURNING id
                """, Integer.class, branchId, receptionistId, staffShiftId);
        paymentMethodId = jdbc.queryForObject(
                "INSERT INTO payment_method (code, name, is_cash) VALUES ('QACASH', 'QA cash', TRUE) RETURNING id",
                Integer.class);
        customerId = jdbc.queryForObject(
                "INSERT INTO customer (anonymous_code) VALUES ('QA000000001') RETURNING id", Integer.class);
        int roomTypeId = jdbc.queryForObject(
                "INSERT INTO room_type (name, description) VALUES ('QA type', 'QA') RETURNING id", Integer.class);
        stayShiftId = jdbc.queryForObject("SELECT id FROM stay_shift WHERE code = '3H'", Integer.class);
        roomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number) VALUES (?, ?, 'Q1', 'QG1') RETURNING id
                """, Integer.class, branchId, roomTypeId);
        rateId = jdbc.queryForObject("""
                INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from)
                VALUES (?, ?, 100.00, DATE '2026-01-01') RETURNING id
                """, Integer.class, roomTypeId, stayShiftId);
        overtimeRateId = jdbc.queryForObject("""
                INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from)
                VALUES (?, 40.00, DATE '2026-01-01') RETURNING id
                """, Integer.class, roomTypeId);
    }

    // ---------------------------------------------------------------- what the database guarantees today

    @Test
    void chargesPaymentsAndTheirVoidsAreWrittenToTheAuditLog() {
        int stayId = insertStay("ACTIVE");
        int chargeId = insertCharge(stayId, "CHG-QA" + stayId);
        int paymentId = insertPayment(chargeId);

        assertThat(auditOperations("stay", stayId)).containsExactly("INSERT");
        assertThat(auditOperations("charge", chargeId)).containsExactly("INSERT");
        assertThat(auditOperations("payment", paymentId)).containsExactly("INSERT");

        // voiding is an UPDATE: the log keeps both the old and the new row, and the reason
        jdbc.update("UPDATE charge SET status = 'VOIDED', void_reason = 'QA: duplicate charge' WHERE id = ?", chargeId);
        jdbc.update("UPDATE payment SET voided = TRUE WHERE id = ?", paymentId);
        assertThat(auditOperations("charge", chargeId)).containsExactly("INSERT", "UPDATE");
        Map<String, Object> voidRow = jdbc.queryForMap("""
                SELECT old_values ->> 'status' AS old_status, new_values ->> 'status' AS new_status,
                       new_values ->> 'void_reason' AS reason, logged_at
                FROM audit_log WHERE table_name = 'charge' AND record_id = ? AND operation = 'UPDATE'
                """, chargeId);
        assertThat(voidRow.get("old_status")).isEqualTo("ISSUED");
        assertThat(voidRow.get("new_status")).isEqualTo("VOIDED");
        assertThat(voidRow.get("reason")).isEqualTo("QA: duplicate charge");
        assertThat(voidRow.get("logged_at")).isNotNull();
        assertThat(auditOperations("payment", paymentId)).containsExactly("INSERT", "UPDATE");
    }

    @Test
    void whenTheTransactionIdentifiesTheUserTheTriggerRecordsTheActor() {
        int stayId = insertStay("ACTIVE");
        int chargeId = new TransactionTemplate(transactionManager).execute(status -> {
            jdbc.queryForObject("SELECT set_config('app.user_id', ?, true)", String.class,
                    Integer.toString(receptionistId));
            return insertCharge(stayId, "CHG-QB" + stayId);
        });
        assertThat(jdbc.queryForObject(
                "SELECT user_id FROM audit_log WHERE table_name = 'charge' AND record_id = ?", Integer.class,
                chargeId)).isEqualTo(receptionistId);
    }

    @Test
    void moneyRecordsCannotBeDeleted() {
        int stayId = insertStay("ACTIVE");
        int chargeId = insertCharge(stayId, "CHG-QC" + stayId);
        int paymentId = insertPayment(chargeId);
        expectSqlState("RN081", () -> jdbc.update("DELETE FROM payment WHERE id = ?", paymentId));
        expectSqlState("RN081", () -> jdbc.update("DELETE FROM charge WHERE id = ?", chargeId));
        expectSqlState("RN081", () -> jdbc.update("DELETE FROM stay WHERE id = ?", stayId));
        expectSqlState("RN081", () -> jdbc.update("DELETE FROM cash_register_shift WHERE id = ?", cashRegisterShiftId));
    }

    @Test
    void theAuditLogRejectsUpdatesAndDeletes() {
        int stayId = insertStay("ACTIVE");
        insertCharge(stayId, "CHG-QD" + stayId);
        expectSqlState("RN082", () -> jdbc.update("UPDATE audit_log SET user_id = NULL"));
        expectSqlState("RN082", () -> jdbc.update("DELETE FROM audit_log"));
    }

    private static void expectSqlState(String sqlState, ThrowableAssert.ThrowingCallable statement) {
        assertThatThrownBy(statement).isInstanceOf(DataAccessException.class)
                .rootCause().isInstanceOf(SQLException.class)
                .satisfies(cause -> assertThat(((SQLException) cause).getSQLState()).isEqualTo(sqlState));
    }

    @Test
    void auditTriggersCoverTheMoneyTables() {
        List<String> audited = jdbc.queryForList("""
                SELECT DISTINCT event_object_table FROM information_schema.triggers
                WHERE trigger_name LIKE 'trg\\_%\\_audit' ESCAPE '\\'
                """, String.class);
        assertThat(audited).contains("charge", "payment", "stay", "reservation", "cash_register_shift",
                "cash_register_reopening", "customer_order", "customer_order_item", "rate", "overtime_rate");
    }

    // ------------------------------------------------------------ known gaps (H-04): run with -Dqa.knownGaps=true

    /**
     * H-04: BillingUseCase.createCharge never identifies the actor itself; the check-out flow does it (StaysUseCase,
     * verified end to end in StayPaymentFlowSecurityIntegrationTests). Anything calling createCharge directly
     * would leave audit_log.user_id NULL, because nothing enforces a non-NULL actor.
     */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_chargeCreatedThroughTheUseCaseRecordsTheActorInTheAuditLog() {
        int stayId = insertStay("ACTIVE");
        var actor = new AuthenticatedUser(receptionistId, SecurityFixture.usernameOf(Role.RECEPTIONIST),
                Role.RECEPTIONIST, branchId);
        var result = billing.createCharge(new CreateChargeCommand(stayId, SCHEDULED_END, cashRegisterShiftId,
                BigDecimal.ZERO, BigDecimal.ZERO), actor);
        Integer chargeId = jdbc.queryForObject("SELECT id FROM charge WHERE receipt_number = ?", Integer.class,
                result.receiptNumber());
        assertThat(jdbc.queryForObject(
                "SELECT user_id FROM audit_log WHERE table_name = 'charge' AND record_id = ?", Integer.class,
                chargeId)).as("audit_log.user_id for a charge created through BillingUseCase").isEqualTo(receptionistId);
    }

    /** H-04: voids only change a status/flag; nobody records who voided or when, and payment has no reason. */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_voidsRecordActorTimestampAndReasonInTheirOwnRow() {
        for (String table : List.of("payment", "charge", "stay", "reservation")) {
            List<String> columns = jdbc.queryForList(
                    "SELECT column_name FROM information_schema.columns WHERE table_name = ?", String.class, table);
            assertThat(columns).as("void columns on %s", table).contains("voided_by", "voided_at");
            assertThat(columns.stream().anyMatch(c -> c.contains("void") && c.contains("reason")))
                    .as("void reason on %s", table).isTrue();
        }
    }

    /** H-04: the application role owns the tables, so it can wipe the log or turn the triggers off. */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_theApplicationRoleCannotBypassTheTriggers() {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly(); // never persist what this test does
            assertThatThrownBy(() -> jdbc.execute("TRUNCATE audit_log")).as("TRUNCATE audit_log").isNotNull();
        });
    }


    /** H-04: rate changes made through the admin API are logged, but with the actor NULL. */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_rateChangesThroughTheApiRecordTheAdministrator() throws Exception {
        putRoomTypeRates(nextAmount());
        assertThat(jdbc.queryForList("""
                SELECT user_id FROM audit_log WHERE table_name = 'rate' ORDER BY id DESC LIMIT 1
                """, Integer.class)).as("actor of the latest rate change").containsExactly(administratorId);
    }

    /**
     * H-13: saving rates twice on the same day edits the row in place (DbPricingRepository.saveRate). A stay
     * created in between points at that row through stay.rate_id, so its price silently changes afterwards.
     */
    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_sameDayRateEditsDoNotRewriteTheRateOfAnExistingStay() throws Exception {
        BigDecimal first = nextAmount();
        putRoomTypeRates(first);
        int rateOfTheStay = jdbc.queryForObject("""
                SELECT id FROM rate WHERE room_type_id = 1 AND stay_shift_id = ?
                  AND valid_from = (now() AT TIME ZONE 'UTC')::date
                """, Integer.class, stayShiftId);
        int stayId = insertStay("ACTIVE", rateOfTheStay);

        putRoomTypeRates(nextAmount());

        BigDecimal amountSeenByBilling = jdbc.queryForObject(
                "SELECT r.amount FROM stay s JOIN rate r ON r.id = s.rate_id WHERE s.id = ?", BigDecimal.class, stayId);
        assertThat(amountSeenByBilling).as("amount billing would read for a stay created at %s", first)
                .isEqualByComparingTo(first);
    }

    // ------------------------------------------------------------------------------------- fixture helpers

    private List<String> auditOperations(String table, int recordId) {
        return jdbc.queryForList(
                "SELECT operation FROM audit_log WHERE table_name = ? AND record_id = ? ORDER BY id", String.class,
                table, recordId);
    }


    private BigDecimal nextAmount() {
        return new BigDecimal("100.00").add(new BigDecimal(priceCounter.incrementAndGet()));
    }

    /** Saves rates for room type 1 (Estándar, seeded) through the real endpoint, as the administrator. */
    private void putRoomTypeRates(BigDecimal amount) throws Exception {
        List<Integer> shifts = jdbc.queryForList("SELECT id FROM stay_shift ORDER BY id", Integer.class);
        String rates = shifts.stream().map(id -> "{\"stayShiftId\":" + id + ",\"amount\":" + amount + "}")
                .collect(java.util.stream.Collectors.joining(","));
        mvc.perform(put("/api/admin/rates/room-types/1")
                        .header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(administratorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rates\":[" + rates + "],\"hourlyAmount\":" + amount + "}"))
                .andExpect(status().isOk());
    }

    private int insertStay(String status) {
        return insertStay(status, rateId);
    }

    private int insertStay(String status, int rateOfTheStay) {
        // each stay gets its own room: one active stay per room is enforced by a partial unique index
        int n = roomCounter.incrementAndGet();
        int room = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number)
                SELECT branch_id, room_type_id, ?, ? FROM room WHERE id = ? RETURNING id
                """, Integer.class, "R" + n, "G" + n, roomId);
        return jdbc.queryForObject("""
                INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at,
                                  scheduled_end_at, rate_id, overtime_rate_id, surcharge_percentage, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?) RETURNING id
                """, Integer.class, room, customerId, stayShiftId, receptionistId, Timestamp.from(CHECK_IN),
                Timestamp.from(SCHEDULED_END), rateOfTheStay, overtimeRateId, status);
    }

    private int insertCharge(int stayId, String receipt) {
        return jdbc.queryForObject("""
                INSERT INTO charge (receipt_number, stay_id, cash_register_shift_id, user_id, shift_price, total)
                VALUES (?, ?, ?, ?, 100.00, 100.00) RETURNING id
                """, Integer.class, receipt, stayId, cashRegisterShiftId, receptionistId);
    }

    private int insertPayment(int chargeId) {
        return jdbc.queryForObject("""
                INSERT INTO payment (cash_register_shift_id, payment_method_id, charge_id, amount, user_id)
                VALUES (?, ?, ?, 100.00, ?) RETURNING id
                """, Integer.class, cashRegisterShiftId, paymentMethodId, chargeId, receptionistId);
    }
}
