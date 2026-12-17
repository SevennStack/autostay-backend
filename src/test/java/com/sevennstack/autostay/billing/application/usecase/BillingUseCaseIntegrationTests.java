package com.sevennstack.autostay.billing.application.usecase;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.billing.domain.dto.CreateChargeCommand;
import com.sevennstack.autostay.billing.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies charge creation, discount application, authorization, and transaction participation. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BillingUseCaseIntegrationTests {
    private static final ZoneId BUSINESS_TIME_ZONE = ZoneId.of("America/Guatemala");
    private static final Instant CHECK_IN = LocalDateTime.of(2026, 5, 10, 10, 0)
            .atZone(BUSINESS_TIME_ZONE).toInstant();
    private static final Instant SCHEDULED_END = CHECK_IN.plus(Duration.ofHours(3));

    @Autowired JdbcTemplate jdbc;
    @Autowired BillingUseCase billingUseCase;
    @Autowired PlatformTransactionManager transactionManager;

    private String suffix;
    private int branchId;
    private int receptionistId;
    private int staffShiftId;
    private int cashRegisterShiftId;
    private int customerId;
    private int roomTypeId;
    private int roomId;
    private int stayShiftId;
    private int rateId;
    private int overtimeRateId;
    private int activeStayId;
    private AuthenticatedUser receptionist;

    /** Creates isolated PostgreSQL records for one charge scenario. */
    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        restoreDiscountSettings();
        createCashierAndRegister();
        createStayReferences();
        activeStayId = insertActiveStay(CHECK_IN);
        receptionist = new AuthenticatedUser(receptionistId, "r" + suffix, Role.RECEPTIONIST, branchId);
    }

    /** Removes scenario records and restores the global discount settings. */
    @AfterEach
    void tearDown() {
        if (customerId > 0) {
            jdbc.update("DELETE FROM charge WHERE stay_id IN (SELECT id FROM stay WHERE customer_id = ?)",
                    customerId);
            jdbc.update("DELETE FROM stay WHERE customer_id = ?", customerId);
            jdbc.update("DELETE FROM customer WHERE id = ?", customerId);
        }
        if (cashRegisterShiftId > 0) {
            jdbc.update("DELETE FROM cash_register_shift WHERE id = ?", cashRegisterShiftId);
        }
        if (staffShiftId > 0) {
            jdbc.update("DELETE FROM staff_shift WHERE id = ?", staffShiftId);
        }
        if (roomId > 0) {
            jdbc.update("DELETE FROM room WHERE id = ?", roomId);
        }
        if (rateId > 0) {
            jdbc.update("DELETE FROM rate WHERE id = ?", rateId);
        }
        if (overtimeRateId > 0) {
            jdbc.update("DELETE FROM overtime_rate WHERE id = ?", overtimeRateId);
        }
        if (stayShiftId > 0) {
            jdbc.update("DELETE FROM stay_shift WHERE id = ?", stayShiftId);
        }
        if (roomTypeId > 0) {
            jdbc.update("DELETE FROM room_type WHERE id = ?", roomTypeId);
        }
        if (receptionistId > 0) {
            jdbc.update("DELETE FROM user_account WHERE id = ?", receptionistId);
        }
        restoreDiscountSettings();
    }

    /** Persists historical pricing, overtime, consumption, deposit, and the fifth-visit discount. */
    @Test
    void createsChargeFromHistoricalRatesAndDiscountsTheFifthVisit() {
        insertCompletedStays(4);

        var result = billingUseCase.createCharge(command(SCHEDULED_END.plus(Duration.ofMinutes(40)),
                new BigDecimal("25.00"), new BigDecimal("10.00")), receptionist);

        // The stored stay surcharge is 20%; three overtime intervals and the fifth visit are included.
        assertThat(result.receiptNumber()).matches("CHG-[A-F0-9]{16}");
        assertThat(result.visitCount()).isEqualTo(5);
        assertThat(result.shiftPrice()).isEqualByComparingTo("120.00");
        assertThat(result.overtimeMinutes()).isEqualTo(40);
        assertThat(result.overtimeIntervals()).isEqualTo(3);
        assertThat(result.overtimeCharge()).isEqualByComparingTo("36.00");
        assertThat(result.consumptionAmount()).isEqualByComparingTo("25.00");
        assertThat(result.discountPercentage()).isEqualByComparingTo("10.00");
        assertThat(result.discountAmount()).isEqualByComparingTo("15.60");
        assertThat(result.appliedDeposit()).isEqualByComparingTo("10.00");
        assertThat(result.total()).isEqualByComparingTo("155.40");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM stay WHERE id = ?", String.class, activeStayId))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT check_out_at FROM stay WHERE id = ?", Timestamp.class,
                activeStayId)).isNull();
    }

    /** Leaves the discount at zero when the current stay is only the fourth visit. */
    @Test
    void doesNotDiscountTheFourthVisit() {
        insertCompletedStays(3);

        var result = billingUseCase.createCharge(
                command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO), receptionist);

        assertThat(result.visitCount()).isEqualTo(4);
        assertThat(result.discountPercentage()).isEqualByComparingTo("0.00");
        assertThat(result.discountAmount()).isEqualByComparingTo("0.00");
        assertThat(result.total()).isEqualByComparingTo("120.00");
    }

    /** Refuses a second active charge for the same stay. */
    @Test
    void rejectsASecondIssuedChargeForTheStay() {
        CreateChargeCommand command = command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO);
        billingUseCase.createCharge(command, receptionist);

        RuntimeException failure = captureChargeFailure(command, receptionist);
        assertThat(failure)
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("charge_already_issued");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isEqualTo(1);
    }

    /** Rejects closed register shifts before writing a charge. */
    @Test
    void rejectsAClosedCashRegisterShift() {
        jdbc.update("UPDATE cash_register_shift SET status = 'CLOSED', closed_at = now(), closed_by = ?, "
                + "expected_cash = 0, declared_cash = 0 "
                + "WHERE id = ?", receptionistId, cashRegisterShiftId);

        RuntimeException failure = captureChargeFailure(
                command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO), receptionist);
        assertThat(failure)
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cash_register_shift_unavailable");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isZero();
    }

    /** Rejects non-receptionist actors before reading or writing charge data. */
    @Test
    void rejectsAnUnauthorizedActor() {
        AuthenticatedUser manager = new AuthenticatedUser(receptionistId, "manager", Role.MANAGER, branchId);

        RuntimeException failure = captureChargeFailure(
                command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO), manager);
        assertThat(failure)
                .isInstanceOf(ForbiddenException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isZero();
    }

    /** Fails closed when required discount settings are missing. */
    @Test
    void missingDiscountConfigurationDoesNotPersistACharge() {
        jdbc.update("DELETE FROM system_configuration WHERE configuration_key = ?",
                "monthly_visit_discount_percentage");

        RuntimeException failure = captureChargeFailure(
                command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO), receptionist);
        assertThat(failure)
                .isInstanceOf(InvalidSystemConfigurationException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isZero();
    }

    /** Rolls back the charge when the surrounding checkout transaction fails. */
    @Test
    void rollsBackWhenTheCallingCheckoutTransactionFails() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        IllegalStateException failure = null;

        try {
            transaction.execute(new TransactionCallbackWithoutResult() {
                @Override
                protected void doInTransactionWithoutResult(TransactionStatus status) {
                    billingUseCase.createCharge(
                            command(SCHEDULED_END, BigDecimal.ZERO, BigDecimal.ZERO), receptionist);
                    throw new IllegalStateException("checkout payment failed");
                }
            });
        } catch (IllegalStateException exception) {
            failure = exception;
        }
        assertThat(failure).hasMessage("checkout payment failed");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isZero();
    }

    /** Rejects negative financial values without writing a charge. */
    @Test
    void rejectsNegativeConsumptionAndDepositAmounts() {
        RuntimeException consumptionFailure = captureChargeFailure(
                command(SCHEDULED_END, new BigDecimal("-1.00"), BigDecimal.ZERO), receptionist);
        assertThat(consumptionFailure)
                .isInstanceOf(InvalidRequestException.class);
        RuntimeException depositFailure = captureChargeFailure(
                command(SCHEDULED_END, BigDecimal.ZERO, new BigDecimal("-1.00")), receptionist);
        assertThat(depositFailure)
                .isInstanceOf(InvalidRequestException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charge WHERE stay_id = ?", Integer.class,
                activeStayId)).isZero();
    }

    /** Captures a rejected charge command for direct exception assertions. */
    private RuntimeException captureChargeFailure(CreateChargeCommand command, AuthenticatedUser actor) {
        try {
            billingUseCase.createCharge(command, actor);
        } catch (RuntimeException exception) {
            return exception;
        }
        throw new AssertionError("Expected charge creation to fail");
    }

    /** Builds a command with the selected trusted financial amounts. */
    private CreateChargeCommand command(Instant checkOutAt, BigDecimal consumption, BigDecimal deposit) {
        return new CreateChargeCommand(activeStayId, checkOutAt, cashRegisterShiftId, consumption, deposit);
    }

    /** Creates a receptionist and an open register at the test branch. */
    private void createCashierAndRegister() {
        branchId = jdbc.queryForObject("SELECT id FROM branch WHERE name = 'Sucursal Central'", Integer.class);
        receptionistId = jdbc.queryForObject("""
                INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id, active)
                VALUES ('Billing test cashier', ?,
                        (SELECT password_hash FROM user_account WHERE username = 'admin'),
                        (SELECT id FROM role WHERE name = 'Recepcionista'), ?, TRUE)
                RETURNING id
                """, Integer.class, "r" + suffix, branchId);
        staffShiftId = jdbc.queryForObject("""
                INSERT INTO staff_shift (name, start_time, end_time)
                VALUES (?, '08:00', '16:00')
                RETURNING id
                """, Integer.class, "S" + suffix);
        cashRegisterShiftId = jdbc.queryForObject("""
                INSERT INTO cash_register_shift (branch_id, user_id, staff_shift_id)
                VALUES (?, ?, ?)
                RETURNING id
                """, Integer.class, branchId, receptionistId, staffShiftId);
    }

    /** Creates the customer, room, shift, and historical price rows required by the active stay. */
    private void createStayReferences() {
        customerId = jdbc.queryForObject("INSERT INTO customer (anonymous_code) VALUES (?) RETURNING id",
                Integer.class, "C" + suffix);
        roomTypeId = jdbc.queryForObject("""
                INSERT INTO room_type (name, description) VALUES (?, 'Billing test room') RETURNING id
                """, Integer.class, "T" + suffix);
        stayShiftId = jdbc.queryForObject("""
                INSERT INTO stay_shift (code, name, duration_minutes) VALUES (?, 'Billing test shift', 180)
                RETURNING id
                """, Integer.class, "T" + suffix);
        roomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, Integer.class, branchId, roomTypeId, "R" + suffix, "G" + suffix);
        rateId = jdbc.queryForObject("""
                INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from)
                VALUES (?, ?, 100.00, DATE '2026-01-01')
                RETURNING id
                """, Integer.class, roomTypeId, stayShiftId);
        overtimeRateId = jdbc.queryForObject("""
                INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from)
                VALUES (?, 40.00, DATE '2026-01-01')
                RETURNING id
                """, Integer.class, roomTypeId);
    }

    /** Inserts the current stay with a historical 20% surcharge snapshot. */
    private int insertActiveStay(Instant checkInAt) {
        return jdbc.queryForObject("""
                INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at,
                                  scheduled_end_at, rate_id, overtime_rate_id, surcharge_percentage)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 20.00)
                RETURNING id
                """, Integer.class, roomId, customerId, stayShiftId, receptionistId,
                Timestamp.from(checkInAt), Timestamp.from(SCHEDULED_END), rateId, overtimeRateId);
    }

    /** Adds completed visits at the start of the active check-in month. */
    private void insertCompletedStays(int count) {
        for (int visit = 0; visit < count; visit++) {
            Instant checkInAt = LocalDateTime.of(2026, 5, visit + 1, 8, 0)
                    .atZone(BUSINESS_TIME_ZONE).toInstant();
            jdbc.update("""
                    INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at,
                                      scheduled_end_at, rate_id, overtime_rate_id, check_out_user_id,
                                      check_out_at, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED')
                    """, roomId, customerId, stayShiftId, receptionistId, Timestamp.from(checkInAt),
                    Timestamp.from(checkInAt.plus(Duration.ofHours(3))), rateId, overtimeRateId,
                    receptionistId, Timestamp.from(checkInAt.plus(Duration.ofHours(3))));
        }
    }

    /** Restores the migration's global default discount settings after each test. */
    private void restoreDiscountSettings() {
        jdbc.update("""
                INSERT INTO system_configuration (configuration_key, configuration_value)
                VALUES (?, ?), (?, ?)
                ON CONFLICT (configuration_key) DO UPDATE
                SET configuration_value = EXCLUDED.configuration_value
                """, "monthly_visit_discount_min_visits", "5",
                "monthly_visit_discount_percentage", "10");
    }
}